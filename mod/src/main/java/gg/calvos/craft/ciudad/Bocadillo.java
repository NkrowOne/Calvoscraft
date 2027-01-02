package gg.calvos.craft.ciudad;

import gg.calvos.craft.Bedrock;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.Holder;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.protocol.game.ClientboundSoundPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

/**
 * Lo que dice un personaje a quien le hace clic. Sale delante de él, justo debajo de la cara, igual en todos: encima de la cabeza lo taparían los toldos.
 * Se dibuja sobre los bloques, no pasa por el chat y solo lo ve ese jugador.
 */
final class Bocadillo {
	/** Lo que mide por cada bloque que lo separa de quien lo lee: ocupa siempre lo mismo en la pantalla, y de cerca no se sale por abajo. */
	private static final double TAMANO = 0.21, MENOR = 0.06, MAYOR = 2.2;
	/** Hasta dónde llega por arriba, sin taparle la cara: de cerca, algo más, porque el cuerpo queda muy abajo. Y lo que se separa de él: más de lo que alcanza con los brazos y lo que lleve en la mano, para que no lo tape. */
	private static final double BARBILLA = 1.27, DE_CERCA = 1.4, BAJA = 0.11, CARA_A_CARA = 1.3, DELANTE = 1.1;
	/** Si quien lo lee se mueve más que esto, se vuelve a ajustar. Se mira cada pocos tics. */
	private static final double SE_MUEVE = 0.25;
	private static final int AJUSTE = 3;

	/**
	 * @param globo ninguno en Bedrock, donde se lee en {@code aviso}, encima de la barra de objetos
	 * @param pies dónde está quien habla y dónde estaba la última vez que se ajustó
	 */
	private record Vivo(String quien, ServerPlayer para, Globo globo, Component aviso, int hasta, boolean conPie, Vec3[] pies, Vec3[] visto) {
		/** Lo pone delante de quien habla, a la altura y al tamaño que tocan desde donde se lee. */
		void ajustar(ServerLevel nivel) {
			Vec3 ojos = this.para.getEyePosition(), pies = this.pies[0];
			double dx = ojos.x - pies.x, dz = ojos.z - pies.z, lejos = Math.max(0.1, Math.sqrt(dx * dx + dz * dz));
			double cerca = Math.min(DELANTE, lejos / 2), hasta = lejos - cerca;
			double barbilla = pies.y + Math.clamp(DE_CERCA - BAJA * (lejos - CARA_A_CARA), BARBILLA, DE_CERCA);
			this.globo.talla((float) Math.clamp(hasta * TAMANO, MENOR, MAYOR));
			// En la línea que va de los ojos a la barbilla.
			double x = pies.x + dx / lejos * cerca, y = ojos.y + (barbilla - ojos.y) * hasta / lejos - this.globo.alto(), z = pies.z + dz / lejos * cerca;
			if (this.visto[0] == null) {
				this.globo.poner(nivel, x, y, z);
				this.globo.suavizar(AJUSTE);
			} else {
				this.globo.mover(x, y, z);
			}
			this.visto[0] = ojos;
			this.pies[1] = pies;
		}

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
	/** Lo que se le avisa a cada uno con lo próximo que le digan, en líneas. */
	private static final Map<UUID, List<Component>> PIES = new HashMap<>();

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

	/** Si tiene delante lo que le dice alguien. */
	static boolean lee(ServerPlayer j) {
		return VIVOS.stream().anyMatch(v -> v.para == j);
	}

	/** Lo que acaba de decirle no cuenta: si le hace clic, le contesta sin esperar. */
	static void sinEspera(String quien, ServerPlayer j) {
		DICHO.getOrDefault(j.getUUID(), new HashMap<>()).remove(quien);
	}

	/** Si le ha hablado hace tan poco que todavía no le dice nada más. */
	static boolean espera(String quien, ServerPlayer j) {
		Integer antes = DICHO.getOrDefault(j.getUUID(), Map.of()).get(quien);
		return antes != null && j.level().getServer().getTickCount() - antes < ENTRE_FRASES;
	}

	static void olvidar(UUID id) {
		DICHO.remove(id);
		PIES.remove(id);
		CLIC.remove(id);
	}

	/** Un aviso sobre lo que está a punto de decirle alguien. Va al final de su bocadillo: encima de la barra de objetos, uno taparía al otro. */
	static void pie(ServerPlayer j, List<Component> lineas) {
		PIES.put(j.getUUID(), lineas);
	}

	/** Si al final no le han dicho nada, el aviso sale encima de la barra, salvo que aún lo tenga delante en un bocadillo. */
	static void soltarPie(ServerPlayer j) {
		List<Component> pie = PIES.remove(j.getUUID());
		if (pie != null && VIVOS.stream().noneMatch(v -> v.para == j && v.conPie)) {
			MutableComponent todo = Component.empty();
			for (Component l : pie) {
				todo.append(todo.getSiblings().isEmpty() ? "" : ". ").append(l);
			}
			j.sendSystemMessage(todo, true);
		}
	}

	/** @param x dónde tiene los pies quien habla */
	static void decir(ServerLevel nivel, Charla.Repertorio quien, double x, double y, double z, String frase, ServerPlayer para) {
		callar(quien.id, para);
		int ahora = nivel.getServer().getTickCount();
		DICHO.computeIfAbsent(para.getUUID(), k -> new HashMap<>()).put(quien.id, ahora);
		List<Component> pie = PIES.remove(para.getUUID());
		boolean conPie = pie != null;
		pie = conPie ? pie : List.of();
		if (Adorno.esBedrock(para)) {
			// Ahí el texto flotante se montaba con el que tuviera detrás. Encima de la barra solo cabe el último que habla.
			VIVOS.removeIf(v -> v.para == para);
			MutableComponent aviso = Component.empty().append(Component.literal(quien.nombre + "\n").withColor(quien.id.equals("ivy") ? 0xFF55FF : 0xFFFF55)).append(Component.literal(Bedrock.tactil(frase)));
			pie.forEach(l -> aviso.append("\n").append(Bedrock.tactil(l)));
			para.sendOverlayMessage(aviso);
			VIVOS.add(new Vivo(quien.id, para, null, aviso, ahora + duracion(frase), conPie, null, null));
			return;
		}
		Vivo v = new Vivo(quien.id, para, Globo.frase(nivel, frase, pie, j -> j == para), null, ahora + duracion(frase), conPie, new Vec3[] {new Vec3(x, y, z), null}, new Vec3[1]);
		v.ajustar(nivel);
		VIVOS.add(v);
	}

	/** Quien habla ha echado a andar: lo que dice va con él. */
	static void sigue(String quien, double x, double y, double z) {
		for (Vivo v : VIVOS) {
			if (v.globo != null && v.quien.equals(quien)) {
				v.pies[0] = new Vec3(x, y, z);
			}
		}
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
			if (!sobra && v.globo != null && ahora % AJUSTE == 0 && Math.max(v.visto[0].distanceToSqr(v.para.getEyePosition()), v.pies[1].distanceToSqr(v.pies[0])) > SE_MUEVE * SE_MUEVE) {
				v.ajustar(v.para.level());
			}
			return sobra || v.globo != null && v.globo.quitado();
		});
	}

	static void limpiar() {
		VIVOS.clear();
		DICHO.clear();
		PIES.clear();
		CLIC.clear();
	}

	/** Un sonido que solo oye ese jugador. */
	static void sonido(ServerPlayer j, Entity donde, SoundEvent sonido, float volumen, float tono) {
		j.connection.send(new ClientboundSoundPacket(Holder.direct(sonido), SoundSource.NEUTRAL, donde.getX(), donde.getY() + 1.5, donde.getZ(), volumen, tono, j.getRandom().nextLong()));
	}
}
