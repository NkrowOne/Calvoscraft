package gg.calvos.craft.juego;

import gg.calvos.craft.Bedrock;
import gg.calvos.craft.CalvosCraft;
import gg.calvos.craft.ciudad.GranPremio;
import gg.calvos.craft.ciudad.SalaCasino;
import gg.calvos.craft.ciudad.SonidoCasino;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.function.Function;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;

/**
 * Los juegos del Casino que no son la rueda ni las tragaperras (esos, en {@link Suerte}). Cada uno va en su clase y aquí solo se apuntan: qué hace un clic y qué hace en cada tic.
 * Dónde está cada cosa lo decide herramientas/ciudad/casino.py y se lee de «casino» en ciudad.json. El cobro y el pago, siempre por {@link Caja}.
 */
public final class Casino {
	/** Por dónde caen los juegos, para no mirar cada clic del servidor: las dos alas, la rotonda, el salón del jardín y la pista. */
	private static final int OESTE = -57, ESTE = 78, NORTE = 386, SUR = 415;

	/** Lo que hace un clic en ese bloque, o null si no es del juego. */
	private static final List<Function<BlockPos, Consumer<ServerPlayer>>> CLICS = List.of(Veintiuna::en, MesaRuleta::en, CarreraCerdos::en, Maquinas::en, Barra::en);
	private static final List<Consumer<MinecraftServer>> TICS = List.of(Veintiuna::tick, MesaRuleta::tick, CarreraCerdos::tick, Maquinas::tick);
	/** Lo que tiene que valer un premio para celebrarlo con la fanfarria grande. */
	private static final int MAYOR = 1500;
	/** Los que se cuentan en el chat a todo el servidor: los que pagan {@link #VECES} veces la apuesta y al menos {@link #DESDE} monedas, los de {@link #MAYOR} y el bote. */
	private static final int VECES = 20, DESDE = 400;
	/** De una misma persona, otro antes de este tiempo solo si es mayor que el último: así el chat no se llena. */
	private static final long CALMA = 5 * 60_000L;
	/** Cómo se lee cada juego detrás de «en»; los que faltan, con su nombre. */
	private static final Map<String, String> EN = Map.of("Ruleta", "la ruleta", "Veintiuna", "la Veintiuna", "Carrera de cerdos", "la carrera de cerdos", "Megaloot", "la Megaloot");

	private record Contado(int valor, long cuando) {
	}

	private static final Map<UUID, Contado> CONTADOS = new HashMap<>();

	private Casino() {
	}

	static Consumer<ServerPlayer> en(BlockPos p) {
		if (p.getX() < OESTE || p.getX() > ESTE || p.getZ() < NORTE || p.getZ() > SUR) {
			return null;
		}
		for (Function<BlockPos, Consumer<ServerPlayer>> f : CLICS) {
			Consumer<ServerPlayer> que = f.apply(p);
			if (que != null) {
				return que;
			}
		}
		return null;
	}

	/** Si está en el Casino: en cualquiera de sus plantas o en el jardín de las carreras. */
	static boolean dentro(ServerPlayer j) {
		return Proteccion.ciudad(j) && j.getX() >= OESTE && j.getX() <= ESTE + 1 && j.getZ() >= NORTE && j.getZ() <= SUR + 1;
	}

	static void tick(MinecraftServer s) {
		TICS.forEach(t -> t.accept(s));
		GranPremio.tick();
		SalaCasino.tick(s.getTickCount());
		SonidoCasino.tick(s);
	}

	/** Se ha ido del servidor: sus jugadas ya están resueltas en {@link Caja}. */
	static void salir(UUID quien) {
		MenuMesa.olvidar(quien);
	}

	/**
	 * Un premio en monedas, cuando ya se ha enseñado el resultado. Se puede llamar con todos: los que no llegan a {@link Ganadores#GRANDE} no hacen nada.
	 *
	 * @param apuesta lo que ha puesto @param ganado lo que gana; en las mesas, sin contar su apuesta
	 * @param donde encima de qué se celebra
	 */
	public static void premio(UUID quien, String juego, int apuesta, int ganado, Vec3 donde, float rumbo) {
		celebrar(Ganadores.anotar(quien, juego, null, 0, "¤" + Texto.numero(ganado), ganado), null, donde, rumbo, true);
		anunciar(quien, EN.getOrDefault(juego, juego), apuesta, ganado, "¤" + Texto.numero(ganado), false);
	}

	/** Un premio que no son monedas. @param premio cómo se lee: «4 lingotes de netherita» @param valor lo que valdría en monedas, para compararlo con los demás */
	public static void premio(UUID quien, String juego, int apuesta, Item objeto, int cuantos, String premio, int valor, Vec3 donde, float rumbo) {
		celebrar(Ganadores.anotar(quien, juego, objeto, cuantos, premio, valor), objeto, donde, rumbo, true);
		anunciar(quien, EN.getOrDefault(juego, juego), apuesta, valor, cuantos > 1 || premio.startsWith("un") ? premio : (objeto == Items.ELYTRA ? "unos " : "un ") + premio, false);
	}

	/** @param entero con la fanfarria; false si el juego ya tiene los suyos */
	static void celebrar(Ganadores.Ganado g, Item objeto, Vec3 donde, float rumbo, boolean entero) {
		if (g == null) {
			return;
		}
		boolean mayor = g.valor() >= MAYOR;
		GranPremio.celebrar(g.quien(), g.nombre(), g.cara(), g.corto(GranPremio.ANCHO), objeto, mayor, entero, donde, rumbo);
	}

	/**
	 * Cuenta un premio grande en el chat, a todos los que no han silenciado «Otros jugadores». Quien lo gana lo lee siempre. Es el mismo aviso para todos los juegos del Casino.
	 *
	 * @param donde el juego, con su artículo @param valor en monedas @param premio cómo se lee
	 */
	static void anunciar(UUID quien, String donde, int apuesta, int valor, String premio, boolean bote) {
		if (!bote && valor < MAYOR && (valor < DESDE || valor < VECES * apuesta)) {
			return;
		}
		long ahora = System.currentTimeMillis();
		Contado antes = CONTADOS.get(quien);
		boolean calla = !bote && antes != null && ahora - antes.cuando < CALMA && valor <= antes.valor;
		if (!calla) {
			CONTADOS.put(quien, new Contado(valor, ahora));
		}
		ServerPlayer gana = CalvosCraft.servidor().getPlayerList().getPlayer(quien);
		for (ServerPlayer j : CalvosCraft.servidor().getPlayerList().getPlayers()) {
			boolean suyo = j == gana;
			if (!Sesion.iniciada(j) || !suyo && (calla || !Notificaciones.quiere(j, Notificaciones.Tipo.JUGADORES))) {
				continue;
			}
			boolean bedrock = Bedrock.es(j);
			MutableComponent t = Component.empty().append(gana == null || bedrock ? Chat.icono("evento", "") : Chat.premio(gana));
			t.append(Texto.de((bote ? "&6&l¡BOTE! " : "") + "&f&l" + Parcelas.nombre(quien) + " &fgana &e&l" + premio + " &fen " + donde + " "));
			j.sendSystemMessage(suyo || bedrock ? t : t.append(Texto.boton("&8[&7Casino&8]", "/casino", "&7Muestra el camino")));
		}
	}
}
