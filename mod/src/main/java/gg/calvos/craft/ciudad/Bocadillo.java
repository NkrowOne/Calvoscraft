package gg.calvos.craft.ciudad;

import gg.calvos.craft.Bedrock;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.DoubleUnaryOperator;
import net.minecraft.core.Holder;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundSoundPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;

/**
 * Lo que dice un personaje a quien le hace clic. Sale delante de él, justo debajo de la cara, igual en todos: encima de la cabeza lo taparían los toldos.
 * Se dibuja sobre los bloques, no pasa por el chat y solo lo ve ese jugador.
 */
final class Bocadillo {
	/** De lejos se amplía, para que siempre se lea igual de bien. */
	private static final double TAMANO = 0.165, MENOR = 0.4, MAYOR = 0.75;
	/** Hasta dónde llega por arriba, sin taparle la cara, y lo que se separa del cuerpo. */
	private static final double BARBILLA = 1.34, DELANTE = 0.6;

	/** @param globo ninguno en Bedrock, donde se lee en {@code aviso}, encima de la barra de objetos */
	private record Vivo(String quien, ServerPlayer para, Globo globo, Component aviso, int hasta) {
		void quitar() {
			if (this.globo != null) {
				this.globo.quitar();
			}
		}
	}

	private static final List<Vivo> VIVOS = new ArrayList<>();
	/** Lo que tarda un personaje en volver a decirle algo al mismo jugador. */
	private static final int ENTRE_FRASES = 5 * 20;
	/** El aviso de encima de la barra dura tres segundos: se vuelve a mandar mientras haga falta. */
	private static final int REPITE_AVISO = 30;
	/** Con el botón pulsado, el juego repite el clic varias veces por segundo. */
	private static final int REPITE = 10;
	/** Cuándo le habló cada personaje, y cuándo hizo clic por última vez. */
	private static final Map<UUID, Map<String, Integer>> DICHO = new HashMap<>();
	private static final Map<UUID, Integer> CLIC = new HashMap<>();

	private Bocadillo() {
	}

	static int duracion(String frase) {
		return Math.max(60, 36 + frase.length() * 3 / 2);
	}

	/** Un clic en un personaje. @return si es el mismo de antes, que sigue pulsado: entonces no cuenta */
	static boolean pulsado(ServerPlayer j) {
		int t = j.level().getServer().getTickCount();
		Integer antes = CLIC.put(j.getUUID(), t);
		return antes != null && t - antes <= REPITE;
	}

	/** Si le ha hablado hace tan poco que todavía no le dice nada más. */
	static boolean espera(String quien, ServerPlayer j) {
		Integer antes = DICHO.getOrDefault(j.getUUID(), Map.of()).get(quien);
		return antes != null && j.level().getServer().getTickCount() - antes < ENTRE_FRASES;
	}

	static void olvidar(UUID id) {
		DICHO.remove(id);
		CLIC.remove(id);
	}

	/** @param x dónde tiene los pies quien habla */
	static void decir(ServerLevel nivel, Charla.Repertorio quien, double x, double y, double z, String frase, ServerPlayer para) {
		decir(nivel, quien, x, z, alto -> y + BARBILLA - alto, frase, para);
	}

	/** @param pie dónde empieza el bocadillo por abajo, según lo que mida */
	static void decir(ServerLevel nivel, Charla.Repertorio quien, double x, double z, DoubleUnaryOperator pie, String frase, ServerPlayer para) {
		callar(quien.id, para);
		int ahora = nivel.getServer().getTickCount();
		DICHO.computeIfAbsent(para.getUUID(), k -> new HashMap<>()).put(quien.id, ahora);
		if (Adorno.esBedrock(para)) {
			// Ahí el texto flotante se montaba con el que tuviera detrás. Encima de la barra solo cabe el último que habla.
			VIVOS.removeIf(v -> v.para == para);
			Component aviso = Component.empty().append(Component.literal(quien.nombre + "\n").withColor(quien.id.equals("ivy") ? 0xFF55FF : 0xFFFF55)).append(Component.literal(Bedrock.tactil(frase)));
			para.sendOverlayMessage(aviso);
			VIVOS.add(new Vivo(quien.id, para, null, aviso, ahora + duracion(frase)));
			return;
		}
		double dx = para.getX() - x, dz = para.getZ() - z, lejos = Math.max(0.1, Math.sqrt(dx * dx + dz * dz));
		double cerca = Math.min(DELANTE, lejos / 2);
		Globo g = Globo.frase(nivel, frase, (float) Math.clamp(lejos * TAMANO, MENOR, MAYOR), j -> j == para);
		g.poner(nivel, x + dx / lejos * cerca, pie.applyAsDouble(g.alto), z + dz / lejos * cerca);
		VIVOS.add(new Vivo(quien.id, para, g, null, ahora + duracion(frase)));
	}

	static void callar(String quien, ServerPlayer para) {
		VIVOS.removeIf(v -> {
			boolean sobra = v.quien.equals(quien) && v.para == para;
			if (sobra) {
				v.quitar();
			}
			return sobra;
		});
	}

	static void tick(int ahora) {
		VIVOS.removeIf(v -> {
			boolean sobra = v.hasta <= ahora || v.para.isRemoved();
			if (sobra) {
				v.quitar();
			}
			if (!sobra && v.aviso != null && (v.hasta - ahora) % REPITE_AVISO == 0) {
				v.para.sendOverlayMessage(v.aviso);
			}
			return sobra || v.globo != null && v.globo.quitado();
		});
	}

	static void limpiar() {
		VIVOS.clear();
		DICHO.clear();
		CLIC.clear();
	}

	/** Un sonido que solo oye ese jugador. */
	static void sonido(ServerPlayer j, Entity donde, SoundEvent sonido, float volumen, float tono) {
		j.connection.send(new ClientboundSoundPacket(Holder.direct(sonido), SoundSource.NEUTRAL, donde.getX(), donde.getY() + 1.5, donde.getZ(), volumen, tono, j.getRandom().nextLong()));
	}
}
