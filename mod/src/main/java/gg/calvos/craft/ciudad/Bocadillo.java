package gg.calvos.craft.ciudad;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Predicate;
import net.minecraft.core.Holder;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundSoundPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;

/** Lo que dice un personaje, escrito sobre su cabeza. No pasa por el chat y solo lo ven unos pocos. */
final class Bocadillo {
	private static final float TAMANO = 0.4F;
	private static final double OIDO = 9;

	private record Vivo(String quien, ServerPlayer para, Globo globo, int hasta) {
	}

	private static final List<Vivo> VIVOS = new ArrayList<>();

	private Bocadillo() {
	}

	static int duracion(String frase) {
		return Math.max(60, 36 + frase.length() * 3 / 2);
	}

	/** @param para único jugador que lo ve, o null para todos los que estén al lado */
	static void decir(ServerLevel nivel, Charla.Repertorio quien, double x, double y, double z, String frase, ServerPlayer para) {
		int ahora = nivel.getServer().getTickCount();
		callar(quien.id, para);
		// Sin nombre: ya lo lleva cada uno flotando justo debajo.
		Predicate<ServerPlayer> ve = para != null ? j -> j == para : j -> j.distanceToSqr(x, y, z) < OIDO * OIDO;
		Globo g = Globo.frase(nivel, frase, TAMANO, ve).poner(nivel, x, y + quien.alto, z);
		VIVOS.add(new Vivo(quien.id, para, g, ahora + duracion(frase)));
		// En Bedrock los textos flotantes no siempre salen bien: la frase va también encima de la barra de objetos.
		for (ServerPlayer j : nivel.players()) {
			if (Adorno.esBedrock(j) && ve.test(j)) {
				j.sendOverlayMessage(Component.literal(quien.nombre + ": " + frase));
			}
		}
	}

	/** Lo que hay que subir su nombre para que no tape lo que está diciendo; 0 si calla. */
	static double hueco(String quien) {
		double alto = 0;
		for (Vivo v : VIVOS) {
			if (v.quien.equals(quien)) {
				alto = Math.max(alto, v.globo.alto + 0.07);
			}
		}
		return alto;
	}

	static void callar(String quien, ServerPlayer para) {
		VIVOS.removeIf(v -> {
			boolean sobra = v.quien.equals(quien) && (para == null || v.para == null || v.para == para);
			if (sobra) {
				v.globo.quitar();
			}
			return sobra;
		});
	}

	static void tick(int ahora) {
		VIVOS.removeIf(v -> {
			boolean sobra = v.hasta <= ahora || v.para != null && v.para.isRemoved();
			if (sobra) {
				v.globo.quitar();
			}
			return sobra || v.globo.quitado();
		});
	}

	static void limpiar() {
		VIVOS.clear();
	}

	/** Un sonido que solo oye ese jugador. */
	static void sonido(ServerPlayer j, Entity donde, SoundEvent sonido, float volumen, float tono) {
		j.connection.send(new ClientboundSoundPacket(Holder.direct(sonido), SoundSource.NEUTRAL, donde.getX(), donde.getY() + 1.5, donde.getZ(), volumen, tono, j.getRandom().nextLong()));
	}
}
