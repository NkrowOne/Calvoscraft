package gg.calvos.craft.cliente;

import gg.calvos.craft.Marca;
import gg.calvos.craft.red.BuscarPayload;
import gg.calvos.craft.red.HalladosPayload;
import java.util.List;
import java.util.Optional;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.server.dialog.ActionButton;
import net.minecraft.server.dialog.CommonButtonData;
import net.minecraft.server.dialog.action.StaticAction;
import net.minecraft.util.Util;

/**
 * La lista de jugadores de una ventana en la que se busca a alguien: cambia mientras se escribe. Quién coincide y qué ocurre al elegirlo lo dice
 * el servidor (juego/Buscador).
 */
final class BusquedaPropia implements VentanaPropia.Pieza {
	/** Lo que se espera desde la última letra, para no preguntar por cada una. */
	private static final int CALMA = 140;
	private static final int COLUMNAS = 2, FILAS = 3, ALTO = 50, AIRE = 8, TITULO = 24;

	private final VentanaPropia ventana;
	private final String uso;
	/** Los que se ofrecen antes de escribir. */
	private final List<VentanaPropia.Boton> sugeridos;
	private List<VentanaPropia.Boton> salen;
	/** Lo escrito, lo último que se ha preguntado y a qué contesta lo que se ve; vacío si se ven los sugeridos. */
	private String escrito = "", pedido = "", visto = "";
	private int mas;
	private long tecla;
	/** Ha pulsado Intro antes de que llegara la respuesta. */
	private boolean intro;

	BusquedaPropia(VentanaPropia ventana, String uso, List<VentanaPropia.Boton> sugeridos) {
		this.ventana = ventana;
		this.uso = uso;
		this.sugeridos = List.copyOf(sugeridos);
		this.salen = this.sugeridos;
	}

	static void recibir(HalladosPayload p) {
		if (Minecraft.getInstance().gui.screen() instanceof VentanaPropia v && v.busqueda() != null) {
			v.busqueda().hallados(p);
		}
	}

	void tic(EditBox caja) {
		String t = caja.getValue().strip();
		if (!t.equals(this.escrito)) {
			this.escrito = t;
			this.tecla = Util.getMillis();
			this.intro = false;
			if (!BuscarPayload.bastan(t)) {
				this.pedido = "";
				this.ver("", 0, this.sugeridos);
			}
		}
		if (BuscarPayload.bastan(t) && !t.equals(this.pedido) && Util.getMillis() - this.tecla >= CALMA && ClientPlayNetworking.canSend(BuscarPayload.TYPE)) {
			this.pedido = t;
			ClientPlayNetworking.send(new BuscarPayload(this.uso, t));
		}
	}

	private void hallados(HalladosPayload p) {
		if (!p.escrito().equals(this.escrito)) {
			return;
		}
		this.ver(p.escrito(), p.mas(), p.filas().stream().map(this::boton).toList());
		if (this.intro) {
			this.intro = false;
			this.elegir();
		}
	}

	private VentanaPropia.Boton boton(HalladosPayload.Fila f) {
		return this.ventana.boton(new ActionButton(
			new CommonButtonData(Marca.poner(Component.literal(f.nombre()), "cara=" + f.nombre() + (f.enLinea() ? ";linea" : "")), Optional.of(Component.literal(f.nota())), 220),
			Optional.of(new StaticAction(Pantallas.alPulsar(this.ventana.numero(), f.orden())))
		));
	}

	private void ver(String visto, int mas, List<VentanaPropia.Boton> salen) {
		this.visto = visto;
		this.mas = mas;
		if (this.salen != salen) {
			this.salen = salen;
			this.ventana.cambiar(salen);
		}
	}

	/** Intro elige si no hay duda: solo coincide uno, o uno se llama justo así. */
	void intro(EditBox caja) {
		this.tic(caja); // Quien escribe deprisa pulsa Intro antes del siguiente tic.
		if (!BuscarPayload.bastan(this.escrito)) {
			return;
		}
		if (this.visto.equals(this.escrito)) {
			this.elegir();
		} else {
			this.intro = true;
		}
	}

	private void elegir() {
		List<VentanaPropia.Boton> iguales = this.salen.stream().filter(b -> b.marcas.get("cara").equalsIgnoreCase(this.escrito)).toList();
		List<VentanaPropia.Boton> claros = iguales.isEmpty() && this.mas == 0 ? this.salen : iguales;
		if (claros.size() == 1) {
			claros.getFirst().playDownSound(Minecraft.getInstance().getSoundManager());
			claros.getFirst().elegir();
		}
	}

	// ---- Dibujo ----

	/** Siempre lo mismo: la ventana no cambia de tamaño mientras se escribe. */
	@Override
	public float alto() {
		return TITULO + FILAS * (ALTO + AIRE) - AIRE;
	}

	@Override
	public void pintar(Pintor p, float x, float y, float w) {
		boolean busca = !this.visto.isEmpty();
		String nota = this.mas == 0 ? "" : this.mas == 1 ? "Y otro más: escribe otra letra" : "Y otros " + this.mas + ": escribe otra letra";
		int ancho = p.mide("fina_10", nota);
		VentanaPropia.seccion(p, busca ? "Coinciden con «" + p.recortar("gruesa_13", this.visto, 200) + "»" : "Sugerencias", x, y + 13, w - (nota.isEmpty() ? 0 : ancho + 12));
		p.texto("fina_10", nota, x + w - ancho, y + 12, VentanaPropia.SUAVE);
		y += TITULO;
		if (this.salen.isEmpty()) {
			float h = this.alto() - TITULO;
			VentanaPropia.hueco(p, x, y, w, h);
			centrado(p, "gruesa_13", busca ? "Ningún jugador coincide" : "Busca a un jugador", x, y + h / 2 - 4, w, VentanaPropia.BLANCO);
			centrado(p, "fina_12", busca ? "Revisa cómo se escribe su nombre." : "Escribe al menos tres letras de su nombre.", x, y + h / 2 + 16, w, VentanaPropia.SUAVE);
			return;
		}
		float cada = (w - AIRE * (COLUMNAS - 1)) / COLUMNAS;
		for (int i = 0; i < this.salen.size(); i++) {
			float bx = x + i % COLUMNAS * (cada + AIRE), by = y + i / COLUMNAS * (ALTO + AIRE);
			this.ventana.colocar(this.salen.get(i), bx, by, cada, ALTO);
			this.salen.get(i).pintar(p, bx, by, cada, ALTO);
		}
	}

	private static void centrado(Pintor p, String letra, String t, float x, float base, float w, int color) {
		p.texto(letra, t, x + (w - p.mide(letra, t)) / 2F, base, color);
	}
}
