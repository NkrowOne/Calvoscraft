package gg.calvos.craft.juego;

import static net.minecraft.commands.Commands.literal;

import com.google.gson.JsonObject;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import gg.calvos.craft.Bedrock;
import gg.calvos.craft.CalvosCraft;
import gg.calvos.craft.ciudad.Boceto;
import gg.calvos.craft.ciudad.Globo;
import gg.calvos.craft.ciudad.Vida;
import gg.calvos.craft.juego.Premios.Capsula;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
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
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/**
 * La Calvomática: una máquina de bolas gigante, que se ve en {@link gg.calvos.craft.ciudad.Vida} y se toca en los bloques invisibles de debajo. Se paga con monedas del juego, que solo se ganan jugando. El premio se sortea al pagar;
 * la tira de tarjetas ({@link Ruleta}) es espectáculo, y si el jugador se va a mitad se le da igual.
 */
public final class Calvomatica {
	public static final int PRECIO = 100;
	/** A las tantas tiradas sin premio dorado, la siguiente lo es seguro. */
	public static final int SEGURO = 40;
	/** Las que se hacen de una vez con el botón grande. */
	static final int SEGUIDAS = 5;

	// Desde que se para el anillo, en ticks.
	private static final int CENTRA = 5;
	private static final int ENSENA = 14;
	private static final int FIN = ENSENA + 64;
	/** Quien se aleja más de esto pierde el turno. */
	private static final double LEJOS = 26;
	/** A menos de estos bloques se está junto a la máquina: se abre su menú y se puede tirar. */
	private static final double CERCA = 20;
	/** Su clave en Descubre, para la flecha. */
	private static final String LUGAR = "calvomatica";

	/** Boca de la máquina, que mira al este. */
	private static final double X = coordenada("x");
	private static final double Y = coordenada("y");
	private static final double Z = coordenada("z");
	/** Eje de la máquina, a la altura de las tarjetas, y sitio desde el que mira quien tira. */
	private static final Vec3 EJE = new Vec3(X - 4, Y + 1.5, Z);
	private static final Vec3 MIRADOR = new Vec3(X + 8.5, Y - 2.3, Z + 5.5);

	private static Tirada actual;
	private static final List<ServerPlayer> COLA = new ArrayList<>();

	/** Qué cápsula ha pedido cada uno, y si son varias seguidas. */
	private record Pedido(Capsula capsula, boolean varias) {
		int precio() {
			return this.capsula.precio * (this.varias ? SEGUIDAS : 1);
		}

		String orden() {
			return "/calvomatica tirar" + (this.capsula == Capsula.CLASICA ? "" : " " + this.capsula.clave()) + (this.varias ? " cinco" : "");
		}
	}

	private static final Pedido UNA = new Pedido(Capsula.CLASICA, false);
	private static final Map<UUID, Pedido> PEDIDOS = new HashMap<>();
	/** Invitación a jugar que lleva la máquina mientras nadie tira. */
	private static Globo cartel;
	private static final Set<UUID> AVISADOS = new HashSet<>();

	private static final class Tirada {
		final ServerPlayer jugador;
		final Pedido pedido;
		final List<Premios.Premio> premios;
		/** El mejor de todos: el que queda bajo el marco. */
		final Premios.Premio premio;
		final Ruleta ruleta;
		Globo letrero;
		/** Ticks desde que se paró. */
		int parada;
		/** Tarjetas que han pasado bajo el marco. */
		int pasan;
		boolean dado;

		Tirada(ServerPlayer jugador, Pedido pedido, List<Premios.Premio> premios, Premios.Premio premio, Ruleta ruleta) {
			this.jugador = jugador;
			this.pedido = pedido;
			this.premios = premios;
			this.premio = premio;
			this.ruleta = ruleta;
		}
	}

	private Calvomatica() {
	}

	public static void registrar() {
		// Se suma a lo que pone Comandos; va después, así que lo que se repite aquí manda.
		CommandRegistrationCallback.EVENT.register((d, acceso, entorno) -> d.register(
			literal("calvomatica")
				.then(literal("tirar").then(literal("cinco").executes(c -> con(c, j -> tirar(j, Capsula.CLASICA, true))))
					.then(literal("feria").executes(c -> con(c, j -> tirar(j, Capsula.FERIA, false))).then(literal("cinco").executes(c -> con(c, j -> tirar(j, Capsula.FERIA, true)))))
					.then(literal("armas").executes(c -> con(c, j -> tirar(j, Capsula.ARMAS, false))).then(literal("cinco").executes(c -> con(c, j -> tirar(j, Capsula.ARMAS, true))))))
				.then(literal("feria").executes(c -> con(c, j -> ir(j, Capsula.FERIA))))
				.then(literal("armas").executes(c -> con(c, j -> ir(j, Capsula.ARMAS))))
				.then(literal("ayuda").executes(c -> con(c, VentanaCalvomatica::ayuda)))
				.then(literal("premios").executes(c -> con(c, j -> VentanaCalvomatica.premios(j, Capsula.CLASICA)))
					.then(literal("feria").executes(c -> con(c, j -> VentanaCalvomatica.premios(j, Capsula.FERIA))))
					.then(literal("armas").executes(c -> con(c, j -> VentanaCalvomatica.premios(j, Capsula.ARMAS)))))
				.then(literal("auras").executes(c -> con(c, j -> MenuColeccion.abrir(j, Coleccion.Apartado.AURAS))))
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
		MenuCalvomatica.abrir(j, Capsula.CLASICA);
	}

	private static boolean junto(ServerPlayer j) {
		return Proteccion.ciudad(j) && EJE.distanceTo(j.position()) <= CERCA;
	}

	/** /calvomatica: junto a la máquina abre su menú; desde otro sitio señala el camino y, si ya se estaba señalando, deja de hacerlo. */
	static void ir(ServerPlayer j, Capsula capsula) {
		if (junto(j)) {
			MenuCalvomatica.abrir(j, capsula);
		} else if (Proteccion.ciudad(j) && LUGAR.equals(Seguimiento.lugar(j))) {
			Seguimiento.dejar(j);
			j.sendSystemMessage(Descubre.camino(LUGAR, false));
		} else {
			guiar(j);
		}
	}

	private static void guiar(ServerPlayer j) {
		if (!Proteccion.ciudad(j)) {
			Viajes.soloEnCasa(j);
			return;
		}
		Seguimiento.lugar(j, LUGAR);
		j.sendSystemMessage(Descubre.camino(LUGAR, true));
	}

	/** Si el bloque es parte de la máquina. La boca queda en X, la bandeja sale por delante y el resto va hacia atrás. */
	static boolean es(BlockPos p) {
		return p.getX() <= X + 3 && p.getX() >= X - 10 && Math.abs(p.getZ() + 0.5 - Z) <= 5 && p.getY() >= Y - 2.3 && p.getY() < Y + 14;
	}

	private static double coordenada(String eje) {
		JsonObject o = Boceto.DATOS.getAsJsonObject("calvomatica");
		return o.get(eje).getAsDouble();
	}

	public static void tirar(ServerPlayer j) {
		tirar(j, Capsula.CLASICA, false);
	}

	/** @param varias {@link #SEGUIDAS} de una vez, siempre con monedas */
	static void tirar(ServerPlayer j, Capsula capsula, boolean varias) {
		if (!junto(j)) {
			guiar(j);
			return;
		}
		Pedido pide = new Pedido(capsula, varias);
		if (!alcanza(j, pide)) {
			return;
		}
		PEDIDOS.put(j.getUUID(), pide);
		if (actual == null && COLA.isEmpty()) {
			empezar(j);
		} else if (COLA.contains(j)) {
			j.sendSystemMessage(Texto.de("&eYa estás en la cola. Tu turno: &l" + (COLA.indexOf(j) + 1)), true);
		} else {
			COLA.add(j);
			turnos();
		}
	}

	/** Las tiradas gratis solo valen para una, y de la clásica. */
	private static boolean gratis(UUID id, Pedido p) {
		return p.equals(UNA) && Parcelas.cuenta(id).fichas > 0;
	}

	/** Cuántas lleva sin un ultrarraro en esa cápsula. */
	static int sinOro(Parcelas.Cuenta c, Capsula capsula) {
		return capsula == Capsula.CLASICA ? c.sinOro : c.sinOroDe.getOrDefault(capsula.clave(), 0);
	}

	private static void sinOro(Parcelas.Cuenta c, Capsula capsula, int van) {
		if (capsula == Capsula.CLASICA) {
			c.sinOro = van;
		} else {
			c.sinOroDe.put(capsula.clave(), van);
		}
	}

	private static boolean alcanza(ServerPlayer j, Pedido pide) {
		Parcelas.Cuenta c = Parcelas.cuenta(j.getUUID());
		int precio = pide.precio();
		if (gratis(j.getUUID(), pide) || c.monedas >= precio) {
			return true;
		}
		Compras.decirFaltan(j, precio);
		return false;
	}

	/** Se cobra aquí, al llegar el turno, y no al ponerse a la cola. */
	private static void empezar(ServerPlayer j) {
		devolver(j);
		UUID id = j.getUUID();
		Pedido quiere = PEDIDOS.remove(id), pide = quiere == null ? UNA : quiere;
		Capsula capsula = pide.capsula;
		int cuantas = pide.varias ? SEGUIDAS : 1, precio = pide.precio();
		boolean gratis = gratis(id, pide);
		if (!gratis && Parcelas.cuenta(id).monedas < precio) {
			return;
		}
		List<Premios.Premio> premios = new ArrayList<>();
		int antes = sinOro(Parcelas.cuenta(id), capsula), cuenta = antes;
		for (int i = 0; i < cuantas; i++) {
			Premios.Premio x = Premios.sacar(capsula, Azar.SORTEO, cuenta + 1 >= SEGURO);
			cuenta = x.rareza() == Premios.Rareza.CALVA ? 0 : cuenta + 1;
			premios.add(x);
		}
		Premios.Premio p = premios.stream().reduce((a, b) -> b.rareza().ordinal() > a.rareza().ordinal() ? b : a).orElseThrow();
		int sinOro = cuenta;
		if (!gratis) {
			Parcelas.anotar("Calvomática", -precio);
		}
		// Todo en un solo cambio: si el servidor se corta a media animación, se sabe qué devolver (ver devolver).
		Parcelas.cambiar(id, c -> {
			if (gratis) {
				c.fichas--;
			} else {
				c.monedas -= precio;
			}
			c.tirada = antes;
			c.tiradas = cuantas;
			c.tiradaDe = capsula == Capsula.CLASICA ? null : capsula.clave();
			c.tiradaPrecio = gratis ? 0 : precio;
			sinOro(c, capsula, sinOro);
		});
		ServerLevel nivel = (ServerLevel) j.level();
		actual = new Tirada(j, pide, premios, p, new Ruleta(nivel, EJE, MIRADOR, p, Azar.SORTEO));
		// Todos la ven desde el mismo sitio: con el marco justo enfrente y la máquina entera.
		if (j.isPassenger()) {
			j.stopRiding();
		}
		float giro = (float) (Math.toDegrees(Math.atan2(EJE.z - MIRADOR.z, EJE.x - MIRADOR.x)) - 90);
		// La pantalla de Bedrock enseña menos por arriba, donde sale el premio.
		j.teleportTo(nivel, MIRADOR.x, MIRADOR.y, MIRADOR.z, Set.of(), giro, Bedrock.es(j) ? -24 : -20, true);
		repasarCartel(nivel);
		// Quien siga en el sitio (casi siempre, el que acaba de tirar) pasa atrás, a un lado: así no tapa y también lo ve.
		for (ServerPlayer otro : nivel.players()) {
			if (otro != j && !otro.isSpectator() && Sesion.iniciada(otro) && otro.distanceToSqr(MIRADOR) < 4) {
				otro.teleportTo(nivel, MIRADOR.x + 0.4, MIRADOR.y, MIRADOR.z + 4.5, Set.of(), giro + 14, -14, true);
			}
		}
		// En Bedrock, el aviso sobre la barra de objetos taparía el nombre de la tarjeta.
		j.sendSystemMessage(Texto.de("&7Agáchate para omitir la animación"), !Bedrock.es(j));
		sonar(nivel, SoundEvents.LEVER_CLICK, 1, 0.8F);
		sonar(nivel, SoundEvents.TRIDENT_RIPTIDE_1.value(), 0.6F, 1.5F);
	}

	/** Al entrar: si el servidor se cortó antes de entregarle su premio, recupera la tirada. */
	static void devolver(ServerPlayer j) {
		if (Parcelas.cuenta(j.getUUID()).tirada == null || actual != null && actual.jugador.getUUID().equals(j.getUUID())) {
			return;
		}
		if (Parcelas.cuenta(j.getUUID()).tiradaDe != null) {
			// Las tiradas gratis son de la clásica: de las demás se devuelve lo pagado.
			int pagado = Parcelas.cuenta(j.getUUID()).tiradaPrecio;
			Parcelas.anotar("Calvomática", pagado);
			Parcelas.cambiar(j.getUUID(), c -> {
				sinOro(c, Capsula.de(c.tiradaDe), c.tirada);
				c.tirada = null;
				c.tiradaDe = null;
				c.monedas += pagado;
			});
			j.sendSystemMessage(Texto.aviso("&fTu última tirada de la Calvomática se interrumpió. Has recuperado las &e¤" + pagado + "&f."));
			return;
		}
		Parcelas.cambiar(j.getUUID(), c -> {
			c.sinOro = c.tirada;
			c.tirada = null;
			c.fichas += Math.max(1, c.tiradas);
		});
		int cuantas = Math.max(1, Parcelas.cuenta(j.getUUID()).tiradas);
		j.sendSystemMessage(Texto.aviso(cuantas == 1 ? "&fTu última tirada de la Calvomática se interrumpió. Aquí tienes otra gratis. " : "&fTus últimas tiradas de la Calvomática se interrumpieron. Aquí tienes otras " + cuantas + " gratis. ").append(Texto.boton("&a[Usarla]", "/calvomatica tirar", "&7Repite la tirada")));
	}

	private static boolean espera(ServerPlayer j) {
		return !j.isRemoved() && !j.hasDisconnected() && j.isAlive() && Proteccion.ciudad(j) && EJE.distanceTo(j.position()) <= LEJOS;
	}

	private static void turnos() {
		COLA.removeIf(j -> {
			if (espera(j)) {
				return false;
			}
			if (!j.hasDisconnected() && !j.isRemoved()) {
				j.sendSystemMessage(Texto.aviso("&fTe has alejado de la &eCalvomática&f y has perdido el turno."));
			}
			return true;
		});
		for (int i = 0; i < COLA.size(); i++) {
			COLA.get(i).sendSystemMessage(Texto.de(i == 0 ? "&6Calvomática · &fEl siguiente turno es el tuyo" : "&6Calvomática · &fTurno &e&l" + (i + 1) + " &fde la cola"), true);
		}
	}

	private static void dar(Tirada t) {
		if (t.dado) {
			return;
		}
		t.dado = true;
		UUID id = t.jugador.getUUID();
		// Quien ha reaparecido a media tirada ya no es el mismo personaje.
		ServerPlayer ahora = CalvosCraft.servidor().getPlayerList().getPlayer(id), j = ahora == null ? t.jugador : ahora;
		Parcelas.cambiar(id, c -> {
			c.tirada = null;
			c.tiradaDe = null;
		});
		List<String> lineas = new ArrayList<>();
		for (Premios.Premio p : t.premios) {
			lineas.add(p.rareza().color + "&l" + p.nombre() + dar(j, p));
		}
		boolean varias = t.premios.size() > 1, gratis = !varias && t.premio.fichas() > 0;
		j.sendSystemMessage(
			Texto.aviso(varias ? "&fHas obtenido:\n&8· " + String.join("\n&8· ", lineas) + "\n" : "&fHas obtenido " + lineas.getFirst() + "  ")
				.append(varias ? Texto.boton("&b[Otras " + SEGUIDAS + "]", t.pedido.orden(), "&7¤" + t.pedido.precio()) : Texto.boton(gratis ? "&b[Usarla]" : "&b[Otra tirada]", t.pedido.orden(), "&7¤" + t.pedido.precio() + (t.pedido.equals(UNA) ? " o una tirada gratis" : "")))
		);
		if (t.premios.stream().anyMatch(p -> p.tragaperras() > 0)) {
			j.sendSystemMessage(Texto.aviso("&fÚsalas en cualquier tragaperras del Casino. ").append(Texto.boton("&a[Ir al Casino]", "/casino", "&7Una flecha te guía hasta allí")));
		}
		t.premios.forEach(p -> anunciar(j, p));
		Recorrido.hecho(j, Recorrido.Sello.CALVOMATICA);
	}

	/** Entrega uno. Un adorno que ya tiene se cambia por vales. @return lo que se añade a su nombre en el chat */
	private static String dar(ServerPlayer j, Premios.Premio p) {
		UUID id = j.getUUID();
		if (Coleccion.repetido(j, p)) {
			int vales = p.rareza().vales;
			Parcelas.cambiar(id, c -> c.vales += vales);
			return " &7(repetición: +" + vales + (vales == 1 ? " vale)" : " vales)");
		}
		if (p.aura() != null) {
			Parcelas.cambiar(id, c -> {
				c.auras.add(p.aura().clave());
				c.aura = p.aura().clave();
			});
		} else if (p.arma() != null) {
			Armas.conseguir(j, p.arma());
			Mercado.asentar(j);
		} else if (p.feria() != null) {
			Feria.conseguir(j, p.feria());
			Mercado.asentar(j);
		} else if (p.arreglos() > 0) {
			Parcelas.cambiar(id, c -> c.arreglos += p.arreglos());
		} else if (p.monedas() > 0) {
			Parcelas.anotar("Premios de la Calvomática", p.monedas());
			Parcelas.cambiar(id, c -> c.monedas += p.monedas());
		} else if (p.tragaperras() > 0) {
			Parcelas.cambiar(id, c -> c.suerteTiradas += p.tragaperras());
		} else if (p.fichas() > 0) {
			Parcelas.cambiar(id, c -> c.fichas += p.fichas());
		} else {
			Baul.entregar(j, p.icono().get());
			Mercado.asentar(j);
		}
		return "";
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
			.append(Texto.de(r.color + "&l" + (oro ? "✦ ¡ULTRARRARO! " : "◆ ÉPICO ") + "&f" + nombre + " ha obtenido " + r.color + (oro ? "&l" : "") + p.nombre() + " "))
			.append(Texto.boton("&8[&7Calvomática&8]", "/calvomatica", "&fProbabilidad: " + r.peso + " %\n&7Haz clic para participar"));
		for (ServerPlayer otro : j.level().getServer().getPlayerList().getPlayers()) {
			// Quien lo ha sacado ya tiene su propio mensaje.
			if (otro == j || !Sesion.iniciada(otro) || !Notificaciones.quiere(otro, Notificaciones.Tipo.JUGADORES)) {
				continue;
			}
			otro.sendSystemMessage(aviso);
			if (oro) {
				// Un toque de campana para todos, estén donde estén.
				otro.connection.send(new ClientboundSoundPacket(SoundEvents.NOTE_BLOCK_BELL, SoundSource.PLAYERS, otro.getX(), otro.getY(), otro.getZ(), 0.6F, 1.6F, 0));
			}
		}
		if (oro) {
			Discord.ivy("✨ **" + nombre + "** ha obtenido **" + p.nombre().replaceAll("¤(\\d+)", "$1 monedas") + "** en la Calvomática");
		}
	}

	/** Al irse el jugador o apagarse el servidor: el premio no se pierde. */
	public static void cerrar(UUID quien) {
		COLA.removeIf(j -> quien == null || j.getUUID().equals(quien));
		AVISADOS.remove(quien);
		PEDIDOS.remove(quien);
		if (actual != null && (quien == null || actual.jugador.getUUID().equals(quien))) {
			dar(actual);
			recoger();
		}
	}

	private static void recoger() {
		ServerLevel nivel = actual.jugador.level().getServer().overworld();
		actual.ruleta.recoger();
		if (actual.letrero != null) {
			actual.letrero.quitar();
		}
		actual = null;
		repasarCartel(nivel);
	}

	private static void sonar(ServerLevel nivel, SoundEvent s, float volumen, float tono) {
		nivel.playSound(null, X + 3, Y, Z + 1.5, s, SoundSource.BLOCKS, volumen, tono);
	}

	// --- Cartel ---------------------------------------------------------------------------------------

	private static void quitarCartel() {
		if (cartel != null) {
			cartel.quitar();
			cartel = null;
		}
	}

	private static void cartel(ServerLevel nivel) {
		if (cartel != null && cartel.quitado()) {
			quitarCartel();
		}
		if (cartel != null || !nivel.isPositionEntityTicking(BlockPos.containing(EJE))) {
			return;
		}
		// Fijo en la bandeja, como una placa: así no tapa ni sigue a la cámara.
		// Mientras gira la tira no se ve: quedaría debajo del marco y, en Bedrock, por encima del nombre del premio.
		cartel = Globo.aviso(nivel, "&fApunta y haz &e&lclic derecho", 1.1F, j -> actual == null).fijo(-90).poner(nivel, X + 1.72, Y - 0.72, Z);
		// No hay zona de clic aparte: valen los bloques de la máquina (ver es), que se alcanzan desde más lejos que una entidad.
		// Una delante de ellos dejaba un punto muerto entre 3 y 4,5 bloques en el que el clic no hacía nada.
	}

	/** Al empezar y al terminar una tirada, el cartel desaparece y vuelve para quienes estén cerca. */
	private static void repasarCartel(ServerLevel nivel) {
		for (ServerPlayer j : nivel.players()) {
			if (EJE.distanceTo(j.position()) < 64) {
				nivel.getChunkSource().move(j);
			}
		}
	}

	/** Al llegar a donde alcanza el clic, una línea discreta sobre la barra de objetos: una vez por visita. */
	private static void pista(ServerLevel nivel) {
		for (ServerPlayer j : nivel.players()) {
			if (Math.hypot(j.getX() - X, j.getZ() - Z) > 14) {
				AVISADOS.remove(j.getUUID());
			} else if (!AVISADOS.contains(j.getUUID()) && Sesion.iniciada(j) && apunta(j)) {
				AVISADOS.add(j.getUUID());
				j.sendSystemMessage(Texto.de(Bedrock.es(j) ? "&eToca la máquina &fpara participar" : "&fApunta a la máquina y haz &eclic derecho &fpara participar"), true);
			}
		}
	}

	/** Si un clic suyo daría ahora mismo en la máquina. */
	private static boolean apunta(ServerPlayer j) {
		return j.pick(j.blockInteractionRange(), 1, false) instanceof BlockHitResult r && r.getType() == HitResult.Type.BLOCK && es(r.getBlockPos());
	}

	// --- Cada tick ------------------------------------------------------------------------------------

	public static void tick(MinecraftServer servidor) {
		auras(servidor);
		ServerLevel nivel = servidor.overworld();
		if (servidor.getTickCount() % 20 == 0) {
			turnos();
			cartel(nivel);
			if (actual == null) {
				pista(nivel);
			}
		}
		if (actual == null) {
			if (!COLA.isEmpty()) {
				ServerPlayer j = COLA.removeFirst();
				if (espera(j) && alcanza(j, PEDIDOS.getOrDefault(j.getUUID(), UNA))) {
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
			r.ensenar(t.premio, t.premios);
			fiesta(nivel, t);
			dar(t);
		} else if (n > ENSENA) {
			r.brillar(n - ENSENA, t.premio.rareza());
			melodia(nivel, t.premio.rareza(), n - ENSENA - 1);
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
		Vec3 arriba = t.ruleta.frente(1.2, 2.75);
		t.letrero = Globo.aviso(nivel, r.color + "&l¡" + r.nivel + "!\n" + r.color + t.premio.nombre(), 1.5F).fijo(t.ruleta.rumbo()).poner(nivel, arriba.x, arriba.y, arriba.z);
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
			// En combate o a escondidas no se ve: delataría al jugador. Tirando tampoco: se le cruzaría por delante de las tarjetas.
			if (a != null && (actual == null || actual.jugador != j) && !j.isInvisible() && !j.isSpectator() && !j.isShiftKeyDown() && !Combate.enCombate(j) && Sesion.iniciada(j)) {
				ServerLevel nivel = (ServerLevel) j.level();
				Vec3 mira = Vec3.directionFromRotation(0, j.getYRot());
				for (ServerPlayer otro : nivel.players()) {
					if (otro == j && !Bedrock.es(j)) {
						// A quien la lleva le rodea a un paso, salvo por delante: tan cerca de los ojos, un pétalo le taparía la pantalla.
						Vec3 lado = Vec3.directionFromRotation(0, j.getYRot() + 180 + (nivel.getRandom().nextFloat() - 0.5F) * 200);
						nivel.sendParticles(j, a.particula(), false, false, j.getX() + lado.x * 0.9, j.getY() + 2, j.getZ() + lado.z * 0.9, 1, 0.08, 0.12, 0.08, 0);
						continue;
					}
					// En Bedrock son mucho más grandes: la suya le sale a la espalda.
					double atras = otro == j ? 2.2 : 0;
					nivel.sendParticles(otro, a.particula(), false, false, j.getX() - mira.x * atras, j.getY() + 2.1, j.getZ() - mira.z * atras, 1, 0.3, 0.12, 0.3, 0);
				}
			}
		}
	}
}
