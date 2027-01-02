package gg.calvos.craft.juego;

import gg.calvos.craft.Bedrock;
import gg.calvos.craft.CalvosCraft;
import gg.calvos.craft.ciudad.GranPremio;
import gg.calvos.craft.ciudad.SalaCasino;
import gg.calvos.craft.ciudad.SonidoCasino;
import java.util.List;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.function.Function;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.Item;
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
	/** Lo que tiene que valer un premio para anunciarlo a todo el servidor. */
	private static final int ANUNCIA = 1500;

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
	 * @param ganado lo que gana, sin contar su apuesta
	 * @param donde encima de qué se celebra
	 */
	public static void premio(UUID quien, String juego, int ganado, Vec3 donde, float rumbo) {
		celebrar(Ganadores.anotar(quien, juego, null, 0, "¤" + Texto.numero(ganado), ganado), null, donde, rumbo, true);
	}

	/** Un premio que no son monedas. @param premio cómo se lee: «4 lingotes de netherita» @param valor lo que valdría en monedas, para compararlo con los demás */
	public static void premio(UUID quien, String juego, Item objeto, int cuantos, String premio, int valor, Vec3 donde, float rumbo) {
		celebrar(Ganadores.anotar(quien, juego, objeto, cuantos, premio, valor), objeto, donde, rumbo, true);
	}

	/** @param entero con la fanfarria y el anuncio; false si el juego ya tiene los suyos */
	static void celebrar(Ganadores.Ganado g, Item objeto, Vec3 donde, float rumbo, boolean entero) {
		if (g == null) {
			return;
		}
		boolean mayor = g.valor() >= ANUNCIA;
		GranPremio.celebrar(g.quien(), g.nombre(), g.cara(), g.corto(GranPremio.ANCHO), objeto, mayor, entero, donde, rumbo);
		if (mayor && entero) {
			for (ServerPlayer j : CalvosCraft.servidor().getPlayerList().getPlayers()) {
				if (Sesion.iniciada(j) && (j.getUUID().equals(g.quien()) || Notificaciones.quiere(j, Notificaciones.Tipo.JUGADORES))) {
					MutableComponent t = (Bedrock.es(j) ? Component.empty() : Component.empty().append(g.cara()).append(" ")).append(Texto.de("&f" + g.nombre() + " &6&lgana un gran premio: &e" + g.premio() + " &f(" + g.juego() + ") "));
					j.sendSystemMessage(j.getUUID().equals(g.quien()) ? t : t.append(Texto.boton("&8[&7Casino&8]", "/casino", "&7Muestra el camino")));
				}
			}
		}
	}
}
