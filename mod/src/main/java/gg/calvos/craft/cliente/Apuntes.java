package gg.calvos.craft.cliente;

import gg.calvos.craft.red.GestosPayload;
import gg.calvos.craft.red.GestosPayload.Gesto;
import java.util.ArrayList;
import java.util.List;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;

/** Lo que va tocando uno mismo, para contárselo a los demás: se apunta con su momento exacto y se envía una vez por tic. */
final class Apuntes {
	private record Apunte(long cuando, byte que, int n, float fuerza, float dobla) {
	}

	private final List<Apunte> pendientes = new ArrayList<>();

	void apuntar(byte que, int n, float fuerza, float dobla) {
		this.pendientes.add(new Apunte(Solista.ahora(), que, n, fuerza, dobla));
	}

	void borrar() {
		this.pendientes.clear();
	}

	void enviar(String instrumento) {
		long ahora = Solista.ahora();
		for (int i = 0; i < this.pendientes.size(); i += GestosPayload.CABEN) {
			List<Gesto> gestos = this.pendientes.subList(i, Math.min(i + GestosPayload.CABEN, this.pendientes.size())).stream()
				.map(a -> new Gesto((int) Math.min(GestosPayload.HACE, ahora - a.cuando), a.que, (byte) a.n, (byte) Math.round(a.fuerza * 127), (byte) Math.round(Math.clamp(a.dobla, -1, 1) * 100))).toList();
			if (ClientPlayNetworking.canSend(GestosPayload.TYPE)) {
				ClientPlayNetworking.send(new GestosPayload(0, instrumento, 1, (int) ahora, gestos));
			}
		}
		this.pendientes.clear();
	}
}
