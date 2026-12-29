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
import org.joml.Vector3f;
import com.mojang.math.Transformation;

/** Lo que dice un personaje, escrito sobre su cabeza. No pasa por el chat y solo lo ven unos pocos. */
final class Bocadillo {
	private static final int FONDO = 0xDC1E1A2C;
	private static final float TAMANO = 0.45F;
	private static final double OIDO = 9;

	private record Vivo(String quien, ServerPlayer para, Adorno.Letrero letrero, int hasta) {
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
		Component texto = Component.empty()
			.append(Component.literal(quien.nombre).withStyle(s -> s.withBold(true).withColor(Adorno.color(quien.color))))
			.append(Component.literal("\n" + frase).withColor(0xFFFFFF));
		Predicate<ServerPlayer> ve = para != null ? j -> j == para : j -> j.distanceToSqr(x, y, z) < OIDO * OIDO;
		Adorno.Letrero l = new Adorno.Letrero(nivel, texto, 160, FONDO, ve);
		l.setViewRange(0.4F);
		l.setTransformation(new Transformation(null, null, new Vector3f(TAMANO), null));
		l.setPos(x, y + quien.alto, z);
		Vida.pasajera(nivel, l);
		VIVOS.add(new Vivo(quien.id, para, l, ahora + duracion(frase)));
		// En Bedrock los textos flotantes no siempre salen bien: la frase va también encima de la barra de objetos.
		for (ServerPlayer j : nivel.players()) {
			if (Adorno.esBedrock(j) && ve.test(j)) {
				j.sendOverlayMessage(Component.literal(quien.nombre + ": " + frase));
			}
		}
	}

	private static void callar(String quien, ServerPlayer para) {
		VIVOS.removeIf(v -> {
			boolean sobra = v.quien.equals(quien) && (para == null || v.para == null || v.para == para);
			if (sobra) {
				v.letrero.discard();
			}
			return sobra;
		});
	}

	static void tick(int ahora) {
		VIVOS.removeIf(v -> {
			boolean sobra = v.hasta <= ahora || v.para != null && v.para.isRemoved();
			if (sobra) {
				v.letrero.discard();
			}
			return sobra || v.letrero.isRemoved();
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
