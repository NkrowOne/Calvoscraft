package gg.calvos.craft.cliente;

import gg.calvos.craft.juego.Tema;
import gg.calvos.craft.musica.Instrumento;
import gg.calvos.craft.red.GestosPayload;
import gg.calvos.craft.red.GestosPayload.Gesto;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;

/** Lo que va tocando uno mismo, para contárselo a los demás: se apunta con su momento exacto y se envía una vez por tic. */
final class Apuntes {
	private record Apunte(long cuando, byte que, int n, float fuerza, float dobla) {
	}

	private final List<Apunte> pendientes = new ArrayList<>();
	/** Cuándo suena lo último que ha apuntado. */
	private long ultimo;

	void apuntar(byte que, int n, float fuerza, float dobla) {
		this.apuntar(que, n, fuerza, dobla, 0);
	}

	/** Nunca antes que lo anterior. @param tarda lo que falta para que suene, en milésimas */
	void apuntar(byte que, int n, float fuerza, float dobla, float tarda) {
		this.ultimo = Math.max(Solista.ahora() + (long) tarda, this.ultimo);
		this.pendientes.add(new Apunte(this.ultimo, que, n, fuerza, dobla));
	}

	/** Lo que toca la otra mano, que va por su cuenta. */
	void aparte(byte que, int n, float fuerza, float tarda) {
		this.pendientes.add(new Apunte(Solista.ahora() + (long) tarda, que, n, fuerza, 0));
	}

	/** Por dónde va la canción. @param n cuál, o Tema.NINGUNO si se deja */
	void tema(int n, int ms) {
		this.apuntar(Instrumento.TEMA, n, Tema.alto(ms) / 127F, Tema.bajo(ms) / 100F);
	}

	void borrar() {
		this.pendientes.clear();
	}

	void enviar(String instrumento) {
		long ahora = Solista.ahora();
		// Lo que todavía no ha sonado se deja para la próxima vez.
		List<Apunte> van = this.pendientes.stream().filter(a -> a.cuando <= ahora).sorted(Comparator.comparingLong(Apunte::cuando)).toList();
		for (int i = 0; i < van.size(); i += GestosPayload.CABEN) {
			List<Gesto> gestos = van.subList(i, Math.min(i + GestosPayload.CABEN, van.size())).stream()
				.map(a -> new Gesto((int) Math.min(GestosPayload.HACE, ahora - a.cuando), a.que, (byte) a.n, (byte) Math.round(a.fuerza * 127), (byte) Math.round(Math.clamp(a.dobla, -1, a.que == Instrumento.TEMA ? 1.27F : 1) * 100))).toList();
			if (ClientPlayNetworking.canSend(GestosPayload.TYPE)) {
				ClientPlayNetworking.send(new GestosPayload(0, instrumento, 1, (int) ahora, gestos));
			}
		}
		this.pendientes.removeAll(van);
	}
}
