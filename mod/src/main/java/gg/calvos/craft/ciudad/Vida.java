package gg.calvos.craft.ciudad;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.math.Transformation;
import gg.calvos.craft.juego.Fiestas;
import gg.calvos.craft.juego.Texto;
import java.util.ArrayList;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Set;
import java.util.function.Predicate;
import java.util.function.Supplier;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.TagParser;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.TickTask;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Brightness;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityProcessor;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntitySpawnRequest;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/**
 * Todo lo que se mueve o brilla en la ciudad: vecinos, avioneta, rótulos y animales.
 * La noria va aparte, en {@link Noria}. Nada de esto se guarda con el mundo: se crea cuando hay alguien cerca y se rehace si falta.
 */
public final class Vida {
	public static final String ETIQUETA = "calvoscraft_vida";
	public static final String VECINO = "calvoscraft_vecino";
	static final int CICLO = 40;
	/** El de los rótulos de las tiendas: el del hormigón negro. */
	private static final int NEGRO = 0xF0101114;
	private static final Brightness LUZ = new Brightness(15, 15);

	static final class Pieza {
		final double x;
		final double y;
		final double z;
		final Supplier<Entity> crear;
		Entity entidad;

		Pieza(double x, double y, double z, Supplier<Entity> crear) {
			this.x = x;
			this.y = y;
			this.z = z;
			this.crear = crear;
		}

		boolean viva() {
			return this.entidad != null && !this.entidad.isRemoved();
		}
	}

	private static final List<Pieza> PIEZAS = new ArrayList<>();
	/** Las piezas de la avioneta: todas en el centro de la plaza, giran sobre sí mismas y el cliente las anima. */
	private static final List<Pieza> GIROS = new ArrayList<>();
	/** La de Bedrock, que es una sola pieza y la hace girar su propio juego. */
	private static Pieza deBedrock;
	/** Piezas guardadas en una sesión anterior que hay que retirar al acabar el turno. */
	private static final List<Entity> SOBRAN = new ArrayList<>();
	private static final Set<Entity> PROPIAS = Collections.newSetFromMap(new IdentityHashMap<>());

	private Vida() {
	}

	public static void registrar() {
		// Las que quedaron guardadas en una sesión anterior sobran: ya hay otra en su sitio.
		ServerEntityEvents.ENTITY_LOAD.register((e, nivel) -> {
			if (e.entityTags().contains(ETIQUETA) && !PROPIAS.contains(e)) {
				SOBRAN.add(e);
			}
		});
		// Se retiran al acabar el turno: quitar una mientras el juego recorre las del chunk detiene el servidor.
		ServerTickEvents.END_SERVER_TICK.register(s -> {
			SOBRAN.forEach(Entity::discard);
			SOBRAN.clear();
		});
		// Al quedarse la ciudad sin jugadores dejan de verse sin llegar a quitarse; si siguieran ahí, al volver no aparecería nadie en su lugar.
		ServerEntityEvents.ENTITY_UNLOAD.register((e, nivel) -> {
			if (PROPIAS.remove(e) && !e.isRemoved()) {
				MinecraftServer s = nivel.getServer();
				s.schedule(new TickTask(s.getTickCount(), e::discard));
			}
		});
		Charla.registrar();
		ServerLifecycleEvents.SERVER_STOPPING.register(s -> Charla.guardar());
		ServerPlayConnectionEvents.DISCONNECT.register((red, s) -> s.execute(() -> { // Llega por el hilo de la red.
			Charla.olvidar(red.player.getUUID());
			Vecinos.olvidar(red.player.getUUID());
		}));
	}

	// --- Creación ---------------------------------------------------------------------------------

	private static double n(JsonObject o, String clave) {
		return o.get(clave).getAsDouble();
	}

	public static void preparar(ServerLevel nivel) {
		Noria.preparar(Boceto.DATOS.getAsJsonArray("norias"));
		PIEZAS.clear();
		GIROS.clear();
		Estantes.preparar();
		Vecinos.preparar(nivel);
		Ivy.preparar(nivel, Boceto.DATOS.getAsJsonObject("ivy"));
		velo(nivel, -1, "minecraft:light_blue_stained_glass");
		velo(nivel, 1, "minecraft:lime_stained_glass");
		for (JsonElement e : Boceto.DATOS.getAsJsonArray("neones")) {
			JsonObject o = e.getAsJsonObject();
			boolean dibujado = o.has("m");
			texto(nivel, n(o, "x"), n(o, "y"), n(o, "z"), "&l" + o.get("t").getAsString(), (float) n(o, "e"), dibujado ? NEGRO : 0, (float) n(o, "giro"), dibujado ? Adorno::sencillo : null);
			if (dibujado) {
				Comercios.rotulo(nivel, o);
			}
		}
		Comercios.preparar(nivel);
		JsonObject maquina = Boceto.DATOS.getAsJsonObject("calvomatica");
		double mx = n(maquina, "x"), my = n(maquina, "y"), mz = n(maquina, "z");
		texto(nivel, mx - 4, my + 17.2, mz, "&6&l LA CALVOMÁTICA ", 3F, NEGRO, null);
		Esculpidas.preparar(nivel, maquina, Boceto.DATOS.getAsJsonObject("ivy"), Boceto.DATOS.getAsJsonObject("descartada"));
		SalaSuerte.preparar(nivel);
		MaquinaMegaloot.preparar(nivel);
		MaquinaVeta.preparar(nivel);
		MaquinaCaida.preparar(nivel);
		MaquinaCohete.preparar(nivel);
		MaquinaTorre.preparar(nivel);
		MaquinaGarra.preparar(nivel);
		SalaCasino.preparar(nivel);
		MesasCasino.preparar(nivel);
		MarcadorCarrera.preparar(nivel);
		Postes.preparar(nivel);
		Estatua.prepararTodas(nivel);
		Campeon.preparar(nivel);
		Fiestas.olvidar();
		Aros.preparar(nivel);
		Laureada.preparar(nivel);
		ParcelasBedrock.preparar(nivel);
		avioneta(nivel);
		animales(nivel);
	}

	/** Algo que aparece un rato y no debe guardarse con el mundo. */
	public static void pasajera(ServerLevel nivel, Entity e) {
		e.addTag(ETIQUETA);
		PROPIAS.add(e);
		nivel.addFreshEntity(e);
	}

	/** Con las demás no se pelea: con estas sí. Son las criaturas de la caza y la figura con la que se ven en Bedrock. */
	public static boolean sePelea(Entity e) {
		return e instanceof Enemy || e instanceof FigurasBedrock.Doble;
	}

	static Pieza poner(double x, double y, double z, Supplier<Entity> crear) {
		Pieza p = new Pieza(x, y, z, crear);
		PIEZAS.add(p);
		return p;
	}

	/** Lo quita y no vuelve a aparecer. */
	static void quitar(Pieza p) {
		PIEZAS.remove(p);
		if (p.viva()) {
			p.entidad.discard();
		}
	}

	/** Un asiento invisible. Con un solo punto de vida: en Bedrock, los corazones de lo que se monta salen encima de la comida, y así no sale ninguno. */
	public static final String ASIENTO = "{id:\"minecraft:armor_stand\",Invisible:1b,NoGravity:1b,Invulnerable:1b,Silent:1b,Marker:1b,Small:1b,attributes:[{id:\"minecraft:max_health\",base:1d}]}";

	public static Entity deNbt(ServerLevel nivel, String nbt) {
		try {
			return EntityType.loadEntityRecursive(TagParser.parseCompoundFully(nbt), nivel, new EntitySpawnRequest(EntitySpawnReason.STRUCTURE, true), EntityProcessor.NOP);
		} catch (CommandSyntaxException e) {
			throw new IllegalStateException(nbt, e);
		}
	}

	/**
	 * @param fondo el de detrás de las letras, o 0 si ya lo pone un bloque
	 * @param giro hacia dónde mira el rótulo, o null para que siga al jugador
	 */
	private static void texto(ServerLevel nivel, double x, double y, double z, String texto, float tamano, int fondo, Float giro) {
		texto(nivel, x, y, z, texto, tamano, fondo, giro, null);
	}

	/** @param ve quién lo lee, o null si es para todos */
	private static void texto(ServerLevel nivel, double x, double y, double z, String texto, float tamano, int fondo, Float giro, Predicate<ServerPlayer> ve) {
		Component c = Texto.de(texto);
		int cual = ve != null ? 0 : FigurasBedrock.rotulo(texto, tamano);
		if (cual > 0) {
			poner(x, y, z, () -> new FigurasBedrock.Ancla(nivel, "rotulo").con("cual", cual).con("giro", giro == null ? 0 : giro));
		}
		poner(x, y, z, () -> {
			Display.TextDisplay t = new Display.TextDisplay(EntityTypes.TEXT_DISPLAY, nivel) {
				@Override
				public boolean broadcastToPlayer(ServerPlayer j) {
					return (ve == null || ve.test(j)) && !(cual > 0 && Adorno.esBedrock(j)) && super.broadcastToPlayer(j);
				}
			};
			t.setText(c);
			t.setLineWidth(1000);
			t.setBackgroundColor(fondo);
			t.setFlags(Display.TextDisplay.FLAG_SHADOW);
			t.setBrightnessOverride(LUZ);
			t.setTransformation(new Transformation(null, null, new Vector3f(tamano), null));
			t.setViewRange(1.6F);
			if (giro == null) {
				t.setBillboardConstraints(Display.BillboardConstraints.VERTICAL);
			} else {
				t.setYRot(giro);
			}
			return t;
		});
	}

	/** Un bloque suelto, solo para Java. */
	private static Display.BlockDisplay bloque(ServerLevel nivel, String estado, boolean brilla) {
		return bloque(nivel, estado, brilla, j -> !Adorno.esBedrock(j));
	}

	private static Display.BlockDisplay bloque(ServerLevel nivel, String estado, boolean brilla, Predicate<ServerPlayer> ve) {
		Display.BlockDisplay b = new Display.BlockDisplay(EntityTypes.BLOCK_DISPLAY, nivel) {
			@Override
			public boolean broadcastToPlayer(ServerPlayer j) {
				return ve.test(j) && super.broadcastToPlayer(j);
			}
		};
		b.setBlockState(Boceto.bloque(estado));
		if (brilla) {
			b.setBrightnessOverride(LUZ);
		}
		return b;
	}

	/** Lo que llena un portal para quien juega sin los gráficos del servidor. Los demás ven un remolino de luz (herramientas/generar_portales.py). */
	private static void velo(ServerLevel nivel, int lado, String cristal) {
		var c = Ciudad.centroPortal(lado);
		poner(c.x, c.y + 3, c.z, () -> {
			Display.BlockDisplay b = bloque(nivel, cristal, true, Adorno::sencillo);
			b.setTransformation(new Transformation(new Vector3f(-1.5F, -3, -0.05F), null, new Vector3f(3, 3, 0.1F), null));
			return b;
		});
	}

	// --- Avioneta --------------------------------------------------------------------------------

	/** Los giros viajan en 256 partes de vuelta: tres por ciclo es exacto y no da tirones. */
	private static int fase(int ciclo) {
		return ciclo * 3 % 256;
	}

	private static float rumbo(int ciclo) {
		return fase(ciclo) * 360 / 256F;
	}

	/** Dónde la ve el cliente en este instante. */
	static Vec3 avioneta(int t) {
		double a = Math.toRadians(rumbo(t / CICLO) + t % CICLO / (double) CICLO * 3 * 360 / 256);
		return new Vec3(0.5 + 78 * Math.cos(a), 158, 0.5 + 78 * Math.sin(a));
	}

	private static void girar(ServerLevel nivel, double x, double y, double z, Supplier<Display> crear, Transformation forma) {
		GIROS.add(poner(x, y, z, () -> {
			Display d = crear.get();
			d.setViewRange(4);
			d.setTransformation(forma);
			d.setPosRotInterpolationDuration(Noria.TRAMO);
			d.setYRot(rumbo(nivel.getServer().getTickCount() / CICLO + 1));
			return d;
		}));
	}

	/** Punto de la avioneta, a 78 bloques del centro y con el morro hacia delante. */
	private static Transformation vuelo(double delante, double arriba, double lado, float largo, float alto, float ancho) {
		return new Transformation(new Vector3f((float) (78 + lado - ancho / 2), (float) (arriba - alto / 2), (float) (delante - largo / 2)), null, new Vector3f(ancho, alto, largo), null);
	}

	private static void avioneta(ServerLevel nivel) {
		deBedrock = poner(0.5, 158, 0.5, () -> new FigurasBedrock.Ancla(nivel, "avioneta").con("fase", fase(nivel.getServer().getTickCount() / CICLO)));
		record Trozo(String bloque, double delante, double arriba, double lado, float largo, float alto, float ancho) {
		}
		for (Trozo t : List.of(
			new Trozo("white_concrete", 0, 0, 0, 5F, 1.2F, 1.2F), new Trozo("light_blue_concrete", 3, 0, 0, 1.2F, 0.9F, 0.9F), new Trozo("light_blue_stained_glass", 0.8, 0.9, 0, 1.4F, 0.8F, 1F),
			new Trozo("blue_concrete", 0.6, 0.5, 0, 1.6F, 0.2F, 7.4F), new Trozo("blue_concrete", -2.2, 0.2, 0, 1F, 0.2F, 3F), new Trozo("light_blue_concrete", -2.2, 0.9, 0, 1F, 1.4F, 0.2F),
			new Trozo("gray_concrete", 3.8, 0, 0, 0.3F, 2.4F, 0.3F), new Trozo("white_concrete", -4.6, 0, 0, 4F, 0.08F, 0.08F), new Trozo("blue_concrete", -13.3, 0, 0, 13.4F, 2.6F, 0.1F)
		)) {
			girar(nivel, 0.5, 158, 0.5, () -> bloque(nivel, "minecraft:" + t.bloque, true), vuelo(t.delante, t.arriba, t.lado, t.largo, t.alto, t.ancho));
		}
		for (int cara = -1; cara <= 1; cara += 2) {
			girar(nivel, 0.5, 158, 0.5, () -> {
				Display.TextDisplay t = new Display.TextDisplay(EntityTypes.TEXT_DISPLAY, nivel) {
					@Override
					public boolean broadcastToPlayer(ServerPlayer j) {
						return !Adorno.esBedrock(j) && super.broadcastToPlayer(j);
					}
				};
				t.setText(Texto.de("&f&lCALVOS.GG"));
				t.setBackgroundColor(0);
				t.setBrightnessOverride(LUZ);
				return t;
			}, new Transformation(new Vector3f(78 + cara * 0.09F, -0.95F, -13.3F), new Quaternionf().rotateY((float) (cara * Math.PI / 2)), new Vector3f(8.2F), null));
		}
	}

	// --- Animales ----------------------------------------------------------------------------

	private static void animales(ServerLevel nivel) {
		for (JsonElement e : Boceto.DATOS.getAsJsonArray("animales")) {
			JsonObject o = e.getAsJsonObject();
			JsonArray tipos = o.getAsJsonArray("tipos");
			for (int i = 0; i < tipos.size(); i++) {
				double a = i * Math.TAU / tipos.size();
				String tipo = tipos.get(i).getAsString();
				double x = n(o, "x") + 5 * Math.cos(a), z = n(o, "z") + 5 * Math.sin(a);
				double y = Boceto.pisar((int) Math.floor(x), (int) n(o, "y"), (int) Math.floor(z));
				poner(x, y, z, () -> deNbt(nivel, "{id:\"minecraft:" + tipo + "\",Invulnerable:1b,PersistenceRequired:1b}"));
			}
		}
	}

	// --- Cada tick ------------------------------------------------------------------------------------

	private static boolean hayPublico(ServerLevel nivel) {
		for (ServerPlayer j : nivel.players()) {
			if (Plano.radio(j.getBlockX(), j.getBlockZ()) < 330) {
				return true;
			}
		}
		return false;
	}

	public static void tick(ServerLevel nivel) {
		int t = nivel.getServer().getTickCount();
		if (!hayPublico(nivel)) {
			return;
		}
		Nube.tick(nivel, t);
		Comercios.volar(t);
		if (t % 2 != 0) {
			return;
		}
		if (t % 20 == 0) {
			for (Pieza p : PIEZAS) {
				if (!p.viva() && nivel.isPositionEntityTicking(BlockPos.containing(p.x, p.y, p.z))) {
					p.entidad = p.crear.get();
					p.entidad.setPos(p.x, p.y, p.z);
					pasajera(nivel, p.entidad);
				}
			}
			Estantes.tick(nivel);
		}
		if (t % CICLO == 0) {
			for (Pieza p : GIROS) {
				if (p.viva()) {
					p.entidad.setYRot(rumbo(t / CICLO + 1));
					// Que el giro llegue también a quien la ve desde lejos.
					p.entidad.needsSync = true;
				}
			}
			Postes.girar(t);
			if (deBedrock.viva()) {
				((FigurasBedrock.Ancla) deBedrock.entidad).con("fase", fase(t / CICLO));
			}
		}
		Vecinos.tick(nivel, t);
		Ivy.tick(nivel, t);
		Comercios.tick(nivel, t);
		TextosBedrock.tick(nivel, t);
		if (t % 6 == 0) {
			for (JsonElement e : Boceto.DATOS.getAsJsonArray("particulas")) {
				JsonObject o = e.getAsJsonObject();
				nivel.sendParticles(ParticleTypes.SPLASH, n(o, "x"), n(o, "y"), n(o, "z"), 12, 0.5, 0.2, 0.5, 0.1);
			}
		}
	}
}
