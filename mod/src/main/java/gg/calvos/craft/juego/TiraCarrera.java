package gg.calvos.craft.juego;

import gg.calvos.craft.Bedrock;
import gg.calvos.craft.CalvosCraft;
import gg.calvos.craft.PaqueteRecursos;
import gg.calvos.craft.juego.CarreraCerdos.Fase;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FontDescription;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerBossEvent;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.BossEvent;

/**
 * Lo que ven arriba de la pantalla quienes están en la carrera de cerdos: una sola línea, como la de las misiones. Mientras corren, cómo va su cerdo, o el primero si no han apostado, y la barra es lo que lleva recorrido;
 * el resto del tiempo, lo que falta para la próxima. El puesto de los seis ya está sobre cada cerdo y en el cartel (el dueño pidió quitarlo de aquí el 1-1-2027: «más limpio»).
 */
final class TiraCarrera {
	/** La letra de la flecha de las misiones: la única con dibujos que admiten las barras del modpack (cliente/Rotulos). Las caras las dibuja herramientas/generar_menu_misiones.py. */
	private static final FontDescription RUMBO = new FontDescription.Resource(Identifier.fromNamespaceAndPath(CalvosCraft.ID, "rumbo"));
	/** Los segundos de la cuenta atrás más larga: con ellos, la barra está llena. */
	private static final double LLENA = 38;
	/** La de cada jugador. */
	private static final Map<UUID, ServerBossEvent> BARRAS = new HashMap<>();

	private TiraCarrera() {
	}

	/** Se la enseña a estos jugadores y se la quita a los demás. */
	static void ver(Collection<ServerPlayer> quienes) {
		Set<UUID> ahora = quienes.stream().map(ServerPlayer::getUUID).collect(Collectors.toSet());
		BARRAS.entrySet().removeIf(e -> {
			if (ahora.contains(e.getKey())) {
				return false;
			}
			e.getValue().removeAllPlayers();
			return true;
		});
		for (ServerPlayer j : quienes) {
			ServerBossEvent barra = BARRAS.computeIfAbsent(j.getUUID(), k -> new ServerBossEvent(UUID.randomUUID(), Component.empty(), BossEvent.BossBarColor.YELLOW, BossEvent.BossBarOverlay.PROGRESS));
			if (!barra.getPlayers().contains(j)) { // Al volver a entrar o al reaparecer es otro.
				barra.removeAllPlayers();
				barra.addPlayer(j);
			}
		}
	}

	/** @param orden los cerdos, del primero al último @param van por dónde va cada uno, de 0 a 1 @param faltan los segundos para la próxima @param cerradas si ya no se admiten apuestas */
	static void poner(Fase fase, List<Integer> orden, double[] van, int faltan, boolean cerradas) {
		BARRAS.values().forEach(barra -> barra.getPlayers().forEach(j -> {
			CarreraCerdos.Apuesta a = CarreraCerdos.de(j.getUUID());
			int c = a != null ? a.cerdo : orden.getFirst();
			barra.setName(switch (fase) {
				case SALIDA -> Texto.de("&e¡Preparados!");
				case CARRERA -> cerdo(j, c, orden.getFirst() == c ? "va en cabeza" : "va " + (orden.indexOf(c) + 1) + ".º");
				default -> a != null ? cerdo(j, c, "corre en &e" + faltan + " s") : Texto.de((cerradas ? "&eApuestas cerradas. &fSalen en &e" : "&fPróxima carrera en &e") + faltan + " s");
			});
			barra.setProgress((float) Math.clamp(fase == Fase.CARRERA ? van[c] : fase == Fase.SALIDA ? 0 : faltan / LLENA, 0, 1));
		}));
	}

	/** Su cara, su nombre y lo que le pasa. Bedrock tiene la cara en sus propias letras; quien ha rechazado los gráficos no la ve. */
	private static Component cerdo(ServerPlayer j, int c, String que) {
		MutableComponent cara = PaqueteRecursos.tiene(j) && !Bedrock.es(j) ? Component.literal(Character.toString(0xE410 + c)).withStyle(s -> s.withFont(RUMBO).withoutShadow())
			: Component.translatableWithFallback("calvoscraft.cerdo." + (c + 1), "");
		return Component.empty().append(cara).append(Texto.de(" &e" + CarreraCerdos.CERDOS.get(c) + "&f " + que));
	}
}
