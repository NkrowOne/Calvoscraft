package gg.calvos.craft.juego;

import static net.minecraft.commands.Commands.literal;

import com.google.gson.JsonObject;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.math.Transformation;
import gg.calvos.craft.ciudad.Boceto;
import gg.calvos.craft.ciudad.Vida;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Consumer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ItemParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundSoundPacket;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Brightness;
import net.minecraft.util.Prediction;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.Interaction;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

/**
 * La Calvomática: una cabeza calva gigante. Se paga con monedas del juego, que solo se ganan jugando. El premio se sortea al pagar;
 * la tira de tarjetas ({@link Ruleta}) es espectáculo, y si el jugador se va a mitad se le da igual.
 */
public final class Calvomatica {
	public static final String ETIQUETA = "calvoscraft_calvomatica";
	public static final int PRECIO = 100;
	/** A las tantas tiradas sin premio dorado, la siguiente lo es seguro. */
	public static final int SEGURO = 40;

	// Desde que se para el anillo, en ticks.
	private static final int CENTRA = 5;
	private static final int ENSENA = 14;
	private static final int FIN = ENSENA + 64;
	/** Quien se aleja más de esto pierde el turno. */
	private static final double LEJOS = 45;

	/** Boca de la máquina. La máquina mira al este. */
	private static final double X = coordenada("x");
	private static final double Y = coordenada("y");
	private static final double Z = coordenada("z");
	/** Eje de la cabeza, a la altura de las tarjetas, y sitio desde el que mira quien tira. */
	private static final Vec3 EJE = new Vec3(X - 4, Y + 1.5, Z);
	private static final Vec3 MIRADOR = new Vec3(X + 8.5, Y - 2.3, Z + 5.5);

	private static Tirada actual;
	private static final List<ServerPlayer> COLA = new ArrayList<>();
	/** Invitación a jugar que lleva la cabeza mientras nadie tira. */
	private static final List<Entity> CARTEL = new ArrayList<>();

	private static final class Tirada {
		final ServerPlayer jugador;
		final Premios.Premio premio;
		final Ruleta ruleta;
		Display letrero;
		/** Ticks desde que se paró. */
		int parada;
		/** Tarjetas que han pasado bajo el marco. */
		int pasan;
		boolean dado;

		Tirada(ServerPlayer jugador, Premios.Premio premio, Ruleta ruleta) {
			this.jugador = jugador;
			this.premio = premio;
			this.ruleta = ruleta;
		}
	}

	private Calvomatica() {
	}

	public static void registrar() {
		// Va después de Comandos: lo que se repite aquí manda.
		CommandRegistrationCallback.EVENT.register((d, acceso, entorno) -> d.register(
			literal("calvomatica").executes(c -> con(c, VentanaCalvomatica::abrir))
				.then(literal("ayuda").executes(c -> con(c, VentanaCalvomatica::ayuda)))
				.then(literal("premios").executes(c -> con(c, VentanaCalvomatica::premios)))
				.then(literal("auras").executes(c -> con(c, VentanaCalvomatica::auras)))
		));
	}

	private static int con(CommandContext<CommandSourceStack> c, Consumer<ServerPlayer> hacer) throws CommandSyntaxException {
		ServerPlayer j = c.getSource().getPlayerOrException();
		if (Sesion.iniciada(j)) {
			hacer.accept(j);
		}
		return 1;
	}

	public static void abrir(ServerPlayer j) {
		VentanaCalvomatica.abrir(j);
	}

	/** Si el bloque es parte de la cabeza. La boca queda en X, delante, y el resto va hacia atrás. */
	static boolean es(BlockPos p) {
		return p.getX() <= X + 1 && p.getX() >= X - 10 && Math.abs(p.getZ() + 0.5 - Z) <= 5 && p.getY() >= Y - 2.3 && p.getY() < Y + 14;
	}

	private static double coordenada(String eje) {
		JsonObject o = Boceto.DATOS.getAsJsonObject("calvomatica");
		return o.get(eje).getAsDouble();
	}

	/** Los de Bedrock llevan un punto delante del nombre; no ven las tarjetas. */
	private static boolean bedrock(ServerPlayer j) {
		return j.getGameProfile().name().startsWith(".");
	}

	public static void tirar(ServerPlayer j) {
		if (!Proteccion.ciudad(j)) {
			j.sendSystemMessage(Texto.aviso("&cLa Calvomática está en la plaza: &e/ciudad"));
			return;
		}
		if (!alcanza(j)) {
			return;
		}
		if (actual == null && COLA.isEmpty()) {
			empezar(j);
		} else if (COLA.contains(j)) {
			j.sendSystemMessage(Texto.de("&eYa estás en la cola: vas el &l" + (COLA.indexOf(j) + 1) + ".º"), true);
		} else if (EJE.distanceTo(j.position()) > LEJOS) {
			j.sendSystemMessage(Texto.aviso("&eHay alguien tirando. Acércate a la cabeza de la plaza para ponerte a la cola."));
		} else {
			COLA.add(j);
			turnos();
		}
	}

	private static boolean alcanza(ServerPlayer j) {
		Parcelas.Cuenta c = Parcelas.cuenta(j.getUUID());
		if (c.fichas > 0 || c.monedas >= PRECIO) {
			return true;
		}
		j.sendSystemMessage(Texto.aviso("&cTe faltan &e" + (PRECIO - c.monedas) + " monedas&c. Ivy te da más cada día."));
		return false;
	}

	/** Se cobra aquí, al llegar el turno, y no al ponerse a la cola. */
	private static void empezar(ServerPlayer j) {
		UUID id = j.getUUID();
		if (Parcelas.cuenta(id).fichas > 0) {
			Parcelas.cambiar(id, c -> c.fichas--);
		} else if (!Parcelas.pagar(id, PRECIO)) {
			return;
		}
		Premios.Premio p = Premios.sacar(j.getRandom(), Parcelas.cuenta(id).sinOro + 1 >= SEGURO);
		Parcelas.cambiar(id, c -> c.sinOro = p.rareza() == Premios.Rareza.CALVA ? 0 : c.sinOro + 1);
		ServerLevel nivel = (ServerLevel) j.level();
		quitarCartel();
		actual = new Tirada(j, p, new Ruleta(nivel, EJE, MIRADOR, p, j.getRandom()));
		// Todos la ven desde el mismo sitio: con el marco justo enfrente y la cabeza entera.
		if (j.isPassenger()) {
			j.stopRiding();
		}
		float giro = (float) (Math.toDegrees(Math.atan2(EJE.z - MIRADOR.z, EJE.x - MIRADOR.x)) - 90);
		j.teleportTo(nivel, MIRADOR.x, MIRADOR.y, MIRADOR.z, Set.of(), giro, -20, true);
		// Quien siga en el sitio (casi siempre, el que acaba de tirar) pasa atrás, a un lado: así no tapa y también lo ve.
		for (ServerPlayer otro : nivel.players()) {
			if (otro != j && !otro.isSpectator() && Sesion.iniciada(otro) && otro.distanceToSqr(MIRADOR) < 4) {
				otro.teleportTo(nivel, MIRADOR.x + 0.4, MIRADOR.y, MIRADOR.z + 4.5, Set.of(), giro + 14, -14, true);
			}
		}
		if (bedrock(j)) {
			j.sendSystemMessage(Texto.aviso("&fLa Calvomática está girando. Tu premio sale aquí en unos segundos."));
		} else {
			j.sendSystemMessage(Texto.de("&7Agáchate para saltarte el giro"), true);
		}
		sonar(nivel, SoundEvents.LEVER_CLICK, 1, 0.8F);
		sonar(nivel, SoundEvents.TRIDENT_RIPTIDE_1.value(), 0.6F, 1.5F);
	}

	private static boolean espera(ServerPlayer j) {
		return !j.isRemoved() && !j.hasDisconnected() && j.isAlive() && Proteccion.ciudad(j) && EJE.distanceTo(j.position()) <= LEJOS;
	}

	private static void turnos() {
		COLA.removeIf(j -> !espera(j));
		for (int i = 0; i < COLA.size(); i++) {
			COLA.get(i).sendSystemMessage(Texto.de(i == 0 ? "&6Calvomática · &fEres el siguiente" : "&6Calvomática · &fVas el &e&l" + (i + 1) + ".º &fen la cola"), true);
		}
	}

	private static void dar(Tirada t) {
		if (t.dado) {
			return;
		}
		t.dado = true;
		UUID id = t.jugador.getUUID();
		Premios.Premio p = t.premio;
		String resto = "";
		if (p.aura() != null) {
			if (Parcelas.cuenta(id).auras.contains(p.aura().clave())) {
				Parcelas.cambiar(id, c -> c.monedas += p.rareza().repetido);
				resto = " &7(repetida: +" + p.rareza().repetido + " monedas)";
			} else {
				Parcelas.cambiar(id, c -> {
					c.auras.add(p.aura().clave());
					c.aura = p.aura().clave();
				});
			}
		} else if (p.monedas() > 0) {
			Parcelas.cambiar(id, c -> c.monedas += p.monedas());
		} else {
			t.jugador.getInventory().placeItemBackInInventory(p.icono().get(), Prediction.SERVER_ONLY);
		}
		t.jugador.sendSystemMessage(
			Texto.aviso("&fTe ha tocado " + p.rareza().color + "&l" + p.nombre() + resto + "  ").append(Texto.boton("&b[Otra tirada]", "/calvomatica tirar", "&7" + PRECIO + " monedas o una tirada gratis"))
		);
		anunciar(t.jugador, p);
	}

	/** Los épicos y los ultrarraros se cuentan a todo el servidor. */
	private static void anunciar(ServerPlayer j, Premios.Premio p) {
		Premios.Rareza r = p.rareza();
		if (r.ordinal() < Premios.Rareza.MELENA.ordinal()) {
			return;
		}
		String nombre = j.getGameProfile().name();
		boolean oro = r == Premios.Rareza.CALVA;
		Component aviso = Component.empty()
			.append(Texto.de(r.color + "&l" + (oro ? "✦ ¡ULTRARRARO! " : "◆ ÉPICO ") + "&f" + nombre + " ha sacado " + r.color + (oro ? "&l" : "") + p.nombre() + " "))
			.append(Texto.boton("&8[&7Calvomática&8]", "/calvomatica", "&fSale un " + r.peso + " % de las veces\n&7Pulsa para probar tú"));
		for (ServerPlayer otro : j.level().getServer().getPlayerList().getPlayers()) {
			// Quien lo ha sacado ya tiene su propio mensaje.
			if (otro == j || !Sesion.iniciada(otro)) {
				continue;
			}
			otro.sendSystemMessage(aviso);
			if (oro) {
				// Un toque de campana para todos, estén donde estén.
				otro.connection.send(new ClientboundSoundPacket(SoundEvents.NOTE_BLOCK_BELL, SoundSource.PLAYERS, otro.getX(), otro.getY(), otro.getZ(), 0.6F, 1.6F, 0));
			}
		}
		if (oro) {
			Discord.ivy("✨ **" + nombre + "** ha sacado **" + p.nombre() + "** en la Calvomática");
		}
	}

	/** Al irse el jugador o apagarse el servidor: el premio no se pierde. */
	public static void cerrar(UUID quien) {
		COLA.removeIf(j -> quien == null || j.getUUID().equals(quien));
		if (actual != null && (quien == null || actual.jugador.getUUID().equals(quien))) {
			dar(actual);
			recoger();
		}
	}

	private static void recoger() {
		actual.ruleta.recoger();
		if (actual.letrero != null) {
			actual.letrero.discard();
		}
		actual = null;
	}

	private static void sonar(ServerLevel nivel, SoundEvent s, float volumen, float tono) {
		nivel.playSound(null, X + 3, Y, Z + 1.5, s, SoundSource.BLOCKS, volumen, tono);
	}

	// --- Cartel ---------------------------------------------------------------------------------------

	private static void quitarCartel() {
		CARTEL.forEach(Entity::discard);
		CARTEL.clear();
	}

	private static void cartel(ServerLevel nivel) {
		if (CARTEL.stream().anyMatch(Entity::isRemoved)) {
			quitarCartel();
		}
		if (!CARTEL.isEmpty() || !nivel.isPositionEntityTicking(BlockPos.containing(EJE))) {
			return;
		}
		Display.TextDisplay t = letrero(nivel, "&f ¡Mírame y haz \n&e&lCLIC DERECHO!", 2.1F);
		t.setBackgroundColor(0xE0101C34);
		colocar(nivel, t, new Vec3(X + 2.3, Y + 0.6, Z + 0.9));
		// Vale el clic desde unos pasos, sin tener que pegarse a la cabeza.
		Interaction zona = new Interaction(EntityTypes.INTERACTION, nivel);
		zona.setWidth(7);
		zona.setHeight(6);
		zona.setResponse(true);
		zona.addTag(ETIQUETA);
		colocar(nivel, zona, new Vec3(X + 0.5, Y - 2, Z));
	}

	private static void colocar(ServerLevel nivel, Entity e, Vec3 donde) {
		e.setPos(donde);
		Vida.pasajera(nivel, e);
		CARTEL.add(e);
	}

	private static Display.TextDisplay letrero(ServerLevel nivel, String texto, float tamano) {
		Display.TextDisplay t = new Display.TextDisplay(EntityTypes.TEXT_DISPLAY, nivel);
		t.setText(Texto.de(texto));
		t.setLineWidth(1000);
		t.setBillboardConstraints(Display.BillboardConstraints.VERTICAL);
		t.setBrightnessOverride(new Brightness(15, 15));
		t.setTransformation(new Transformation(null, null, new Vector3f(tamano), null));
		return t;
	}

	// --- Cada tick ------------------------------------------------------------------------------------

	public static void tick(MinecraftServer servidor) {
		auras(servidor);
		ServerLevel nivel = servidor.overworld();
		if (servidor.getTickCount() % 20 == 0) {
			turnos();
			if (actual == null) {
				cartel(nivel);
			}
			if (!CARTEL.isEmpty()) {
				// El cartel respira para llamar la atención.
				Display d = (Display) CARTEL.getFirst();
				d.setTransformationInterpolationDuration(20);
				d.setTransformationInterpolationDelay(0);
				d.setTransformation(new Transformation(null, null, new Vector3f(servidor.getTickCount() % 40 == 0 ? 2.1F : 2.3F), null));
			}
		}
		if (actual == null) {
			if (!COLA.isEmpty()) {
				ServerPlayer j = COLA.removeFirst();
				if (espera(j) && alcanza(j)) {
					empezar(j);
				}
			}
			return;
		}
		Tirada t = actual;
		Ruleta r = t.ruleta;
		if (!r.parada()) {
			if (t.jugador.isShiftKeyDown()) {
				r.prisa();
			}
			double falta = r.falta();
			int tick = servidor.getTickCount();
			if (r.tick()) {
				// Cada tarjeta es una nota: mientras corre, un repiqueteo; al frenar, una escala que sube.
				t.pasan++;
				sonar(nivel, SoundEvents.NOTE_BLOCK_HAT.value(), 0.8F, (float) (1.8 - falta));
				if (falta < 0.75) {
					sonar(nivel, SoundEvents.NOTE_BLOCK_XYLOPHONE.value(), 0.55F, nota(ESCALA[t.pasan % ESCALA.length] + (falta < 0.35 ? 0 : -12)));
				}
			}
			// El redoble sube mientras frena y, con la última tarjeta a medio pasar, solo queda el corazón.
			if (falta < 0.55 && falta > 0.2 && tick % 2 == 0) {
				sonar(nivel, SoundEvents.NOTE_BLOCK_SNARE.value(), (float) (0.55 - 0.8 * falta), 0.8F);
			}
			if (falta <= 0.2 && tick % 6 == 0) {
				sonar(nivel, SoundEvents.WARDEN_HEARTBEAT, 1.6F, (float) (1.5 - 2 * falta));
			}
			return;
		}
		int n = t.parada++;
		if (n == CENTRA) {
			r.centrar();
		} else if (n == ENSENA) {
			r.ensenar(t.premio);
			fiesta(nivel, t);
			dar(t);
		} else if (n > ENSENA) {
			r.brillar(n - ENSENA, t.premio.rareza());
			melodia(nivel, t.premio.rareza(), n - ENSENA);
			if (t.premio.rareza() == Premios.Rareza.CALVA) {
				if (n % 3 == 0) {
					// Llueve oro sobre quien ha tirado.
					Vec3 p = r.frente(4, 6);
					nivel.sendParticles(new ItemParticleOption(ParticleTypes.ITEM, Items.GOLD_INGOT), p.x, p.y, p.z, 14, 3, 0.4, 3, 0.02);
				}
				if (n % 10 == 0) {
					Vec3 p = r.frente(1, 3 + nivel.getRandom().nextDouble() * 5).add(0, 0, nivel.getRandom().nextDouble() * 10 - 5);
					nivel.sendParticles(ParticleTypes.FIREWORK, p.x, p.y, p.z, 70, 0.1, 0.1, 0.1, 0.22);
					sonar(nivel, SoundEvents.FIREWORK_ROCKET_LARGE_BLAST, 0.7F, 1.1F);
					sonar(nivel, SoundEvents.FIREWORK_ROCKET_TWINKLE, 0.8F, 1);
				}
			}
			// Con gente esperando, o si se agacha, no se alarga.
			if (n >= FIN || n > ENSENA + 24 && (t.jugador.isShiftKeyDown() || n > ENSENA + 40 && !COLA.isEmpty())) {
				recoger();
			}
		}
	}

	private static void fiesta(ServerLevel nivel, Tirada t) {
		Premios.Rareza r = t.premio.rareza();
		Vec3 p = t.ruleta.frente(1.2, 0);
		Display.TextDisplay letrero = letrero(nivel, r.color + "&l¡" + r.nivel + "!\n" + r.color + t.premio.nombre(), 1.5F);
		letrero.setBackgroundColor(0xC0101820);
		Vec3 arriba = t.ruleta.frente(1.2, 2.75);
		letrero.setPos(arriba);
		Vida.pasajera(nivel, letrero);
		t.letrero = letrero;
		nivel.sendParticles(new DustParticleOptions(r.tinte, 1.4F), p.x, p.y, p.z, 20 + 25 * r.ordinal(), 1.6, 1.6, 1.6, 0);
		sonar(nivel, SoundEvents.AMETHYST_BLOCK_CHIME, 1, 1.2F);
		if (r.ordinal() >= Premios.Rareza.MELENA.ordinal()) {
			sonar(nivel, SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, r == Premios.Rareza.CALVA ? 1.4F : 0.8F, r == Premios.Rareza.CALVA ? 1 : 1.3F);
			sonar(nivel, SoundEvents.BEACON_ACTIVATE, 1.2F, 1.4F);
			nivel.sendParticles(ParticleTypes.END_ROD, p.x, p.y, p.z, 40 * r.ordinal(), 0.4, 0.4, 0.4, 0.18);
		}
		if (r == Premios.Rareza.CALVA) {
			sonar(nivel, SoundEvents.TOTEM_USE, 0.6F, 1.2F);
			nivel.sendParticles(new ItemParticleOption(ParticleTypes.ITEM, Items.GOLD_NUGGET), p.x, p.y, p.z, 120, 0.5, 0.5, 0.5, 0.35);
		}
	}

	/** Escala que van tocando las tarjetas, en semitonos. */
	private static final int[] ESCALA = {0, 2, 4, 7, 9, 12, 9, 7, 4, 2};
	/** Melodía de cada rareza: una nota cada tres ticks, en semitonos; 99 es silencio. */
	private static final int[][] MELODIAS = {{0, 7}, {0, 4, 7, 12}, {0, 4, 7, 12, 7, 12, 16}, {0, 0, 0, 5, 99, 5, 7, 7, 9, 99, 12, 99, 12, 12, 16, 17, 12, 17}};

	private static float nota(int semitonos) {
		return (float) Math.clamp(Math.pow(2, (semitonos - 6) / 12.0), 0.5, 2);
	}

	private static void melodia(ServerLevel nivel, Premios.Rareza r, int n) {
		int[] m = MELODIAS[r.ordinal()];
		if (n % 3 != 0 || n / 3 >= m.length || m[n / 3] == 99) {
			return;
		}
		float tono = nota(m[n / 3]);
		sonar(nivel, SoundEvents.NOTE_BLOCK_BELL.value(), 0.9F, tono);
		if (r.ordinal() >= Premios.Rareza.MELENA.ordinal()) {
			sonar(nivel, SoundEvents.NOTE_BLOCK_PLING.value(), 0.7F, tono);
		}
	}

	private static void auras(MinecraftServer servidor) {
		if (servidor.getTickCount() % 5 != 0) {
			return;
		}
		for (ServerPlayer j : servidor.getPlayerList().getPlayers()) {
			String clave = Parcelas.cuenta(j.getUUID()).aura;
			Premios.Aura a = clave == null ? null : Premios.aura(clave);
			// En combate o a escondidas no se ve: delataría al jugador.
			if (a != null && !j.isInvisible() && !j.isSpectator() && !j.isShiftKeyDown() && !Combate.enCombate(j) && Sesion.iniciada(j)) {
				((ServerLevel) j.level()).sendParticles(a.particula(), j.getX(), j.getY() + 2.1, j.getZ(), 1, 0.3, 0.12, 0.3, 0);
			}
		}
	}

	static Map<Premios.Rareza, String> tabla() {
		Map<Premios.Rareza, String> m = new java.util.EnumMap<>(Premios.Rareza.class);
		for (Premios.Rareza r : Premios.Rareza.values()) {
			m.put(r, r.color + r.nombre + " &7" + r.peso + " %");
		}
		return m;
	}
}
