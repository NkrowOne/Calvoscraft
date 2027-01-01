package gg.calvos.craft.cliente;

import gg.calvos.craft.cliente.BotonPropio.Clase;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractButton;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.input.MouseButtonInfo;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Util;
import net.minecraft.world.level.Level;

/**
 * La pantalla que sale al morir: qué ha pasado, dónde, si los objetos están en la tumba y el botón para reaparecer.
 * Es la del juego por debajo, con sus dos botones: los nuestros los pulsan.
 */
public final class MuertePropia {
	private static final int ANCHO = 520, CABECERA = 96, MARGEN = 20, AIRE = 10, FILA = 56, REAPARECER = 48, SALIR = 38;
	/** Dónde está la luna en el paisaje: se queda a la derecha del texto. */
	private static final int LUNA = 482;

	/** Lo que se cuenta: una figura, lo principal y una frase. */
	private record Dato(String figura, String titulo, String frase) {
	}

	private final List<BotonPropio> botones = new ArrayList<>();
	private final List<Button> suyos;
	private final String titulo, motivo;
	private final GlobalPos donde;
	private final long abierta = Util.getMillis();
	private float x, y, w, h;
	private int filas = -1;

	public MuertePropia(List<Button> suyos, Component titulo, Component motivo, GlobalPos donde, boolean reaparece) {
		this.suyos = suyos;
		this.titulo = titulo.getString();
		// En el chat lleva delante su dibujo, que aquí sobra.
		this.motivo = motivo == null ? "" : motivo.getString().replaceFirst("^[^\\p{L}\\p{N}_.]+\\.?(?=[\\p{L}\\p{N}_])", "");
		this.donde = donde;
		for (int i = 0; i < suyos.size(); i++) {
			Button suyo = suyos.get(i);
			suyo.visible = false;
			BotonPropio b = new BotonPropio(i == 0 ? Clase.DORADO : Clase.SALIR, i == 0 ? reaparece ? "Reaparecer" : suyo.getMessage().getString() : "Salir al menú principal", null, () -> "", () -> suyo.onPress(new MouseButtonInfo(0, 0)));
			b.sirve = () -> suyo.active;
			this.botones.add(b);
		}
	}

	public List<AbstractButton> botones() {
		return List.copyOf(this.botones);
	}

	/** La tumba llega del servidor un momento después de morir: mientras, solo se dice dónde ha sido. */
	private List<Dato> datos() {
		List<Dato> l = new ArrayList<>();
		BlockPos p = this.donde.pos();
		l.add(new Dato("descubre", mundo(this.donde), "Coordenadas: " + p.getX() + ", " + p.getY() + ", " + p.getZ()));
		if (TumbasPropias.sitios.stream().anyMatch(t -> t.sitio().dimension() == this.donde.dimension() && t.sitio().pos().closerThan(p, 24))) {
			l.add(new Dato("tumba", "Tus objetos están en tu tumba", "La brújula señala hacia ella."));
		}
		return l;
	}

	private static String mundo(GlobalPos g) {
		return g.dimension() == Level.OVERWORLD ? "Mundo superior" : g.dimension() == Level.NETHER ? "El Nether" : g.dimension() == Level.END ? "El End" : "Lugar de la derrota";
	}

	private void colocar(int cuantas) {
		this.filas = cuantas;
		Pintor.Medida m = Pintor.Medida.ahora();
		this.w = Math.min(ANCHO, m.ancho() - 24);
		this.h = CABECERA + MARGEN + cuantas * (FILA + AIRE) + 4 + REAPARECER + (this.botones.size() > 1 ? AIRE + SALIR : 0) + MARGEN - 2;
		this.x = Math.round((m.ancho() - this.w) / 2);
		this.y = Math.round((m.alto() - this.h) / 2);
		float cy = this.y + CABECERA + MARGEN + cuantas * (FILA + AIRE) + 4;
		for (int i = 0; i < this.botones.size(); i++) {
			this.botones.get(i).colocar(this.x + MARGEN, cy, this.w - 2 * MARGEN, i == 0 ? REAPARECER : SALIR, m.unidad());
			cy += REAPARECER + AIRE;
		}
	}

	/** Lo que oscurece el mundo: más cuanto más abajo, y con algo de rojo. */
	public static void velo(GuiGraphicsExtractor g, float cuanto) {
		Pintor p = new Pintor(g);
		p.alfa = cuanto;
		p.caja(0, 0, p.ancho, p.alto, 0, 0x8A2A0A18, 0xD4160716, false);
		p.fin();
	}

	public void dibujar(GuiGraphicsExtractor g, int raton, int altura, float a) {
		List<Dato> datos = this.datos();
		if (datos.size() != this.filas) {
			this.colocar(datos.size());
		}
		float entra = Math.min(1, (Util.getMillis() - this.abierta) / 260F);
		velo(g, entra);
		VentanaPropia.tintar(Tinte.NOCHE);
		Pintor p = new Pintor(g);
		VentanaPropia.marco(p, this.x, this.y, this.w, this.h);
		VentanaPropia.cabecera(p, this.x, this.y, this.w, CABECERA, null, 0, 0);
		VentanaPropia.paisaje(p, this.x, this.y, this.w, CABECERA, "escena/noche", this.x + this.w - 50 - LUNA, 780, 72);
		VentanaPropia.bajoCabecera(p, this.x, this.y + CABECERA, this.w);
		float tx = this.x + MARGEN + 78, cabe = this.w - MARGEN - 78 - 86;
		VentanaPropia.posada(p, "tumba", this.x + MARGEN + 33, this.y + CABECERA / 2F, 60, 0);
		List<String> l = this.motivo.isEmpty() ? List.of() : p.partir("fina_14", this.motivo, cabe, 2);
		float base = this.y + CABECERA / 2F - 8 * l.size() + 9;
		p.texto("gruesa_26", this.titulo, tx, base, 0xFFFFFFFF);
		for (String s : l) {
			p.texto("fina_14", s, tx, base += l.indexOf(s) == 0 ? 22 : 17, VentanaPropia.ACOMPANA);
		}
		float cy = this.y + CABECERA + MARGEN;
		for (Dato d : datos) {
			VentanaPropia.hueco(p, this.x + MARGEN, cy, this.w - 2 * MARGEN, FILA);
			p.figura(d.figura, this.x + MARGEN + 10, cy + FILA / 2F - 19, 38);
			p.desde("gruesa_15", d.titulo, this.x + MARGEN + 60, cy + 25, this.w - 2 * MARGEN - 72, VentanaPropia.BLANCO);
			p.desde("fina_12", d.frase, this.x + MARGEN + 60, cy + 42, this.w - 2 * MARGEN - 72, VentanaPropia.SUAVE);
			cy += FILA + AIRE;
		}
		p.fin();
		for (BotonPropio b : this.botones) {
			b.active = b.sirve.getAsBoolean();
			b.extractRenderState(g, raton, altura, a);
		}
	}
}
