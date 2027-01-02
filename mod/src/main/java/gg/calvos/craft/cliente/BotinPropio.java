package gg.calvos.craft.cliente;

import gg.calvos.craft.cliente.VentanaPropia.Boton;
import java.util.List;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.util.ARGB;
import net.minecraft.util.Mth;
import net.minecraft.util.Util;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.AABB;

/**
 * Un cofre de una base pirateada (juego/Pirateo.java): a la izquierda, la pila elegida en grande y el botón para llevársela; a la derecha, lo que hay en él y, debajo, las cinco que se pueden conseguir.
 * Un clic la enseña; otro en la misma se la lleva.
 */
final class BotinPropio extends MenuPropio {
	private static final int POR_FILA = 9, FILAS = 6, SACOS = 5;
	private static final float AIRE = 4, TITULO = 23, FICHA = 112;
	private static final int LUZ = 0xFF6FD8C8;
	/** El hueco de la elegida: cada vez que el servidor contesta, la ventana es otra. */
	private static String elegido;

	private List<Boton> cofre, sacos;
	private Boton llevar, vista;
	private Figura figura;
	private float bajado, sobra;

	BotinPropio(VentanaPropia ventana, Map<String, String> marcas) {
		super(ventana, marcas);
	}

	private void preparar() {
		if (this.llevar != null) {
			return;
		}
		List<Boton> l = this.piezas();
		this.cofre = l.stream().filter(b -> b.marcas.containsKey("hay")).toList();
		this.sacos = l.stream().filter(b -> b.marcas.containsKey("saco")).toList();
		this.elegida = this.cofre.stream().filter(b -> this.sigue && b.marcas.get("pieza").equals(elegido)).findFirst().orElse(this.cofre.stream().filter(b -> !b.marcas.containsKey("no")).findFirst().orElse(this.cofre.isEmpty() ? null : this.cofre.getFirst()));
		this.llevar = this.nuevo("Llevarme esta pila", this::llevarse);
	}

	private boolean puede() {
		return this.elegida != null && !this.elegida.marcas.containsKey("no") && this.cuanto("quedan") > 0;
	}

	private void llevarse() {
		if (this.puede()) {
			this.tocar(this.elegida.marcas.get("pieza"), 0);
		}
	}

	@Override
	boolean alPulsar(Boton b) {
		if (!b.marcas.containsKey("hay")) {
			return true;
		}
		if (b == this.elegida) {
			this.llevarse();
		} else {
			this.elegida = b;
			elegido = b.marcas.get("pieza");
		}
		return true;
	}

	@Override
	float[] dibujar(Pintor p, Boton salida) {
		this.preparar();
		int w = Math.min(p.ancho - 32, ANCHO), h = Math.min(p.alto - 24, ALTO), izq = Math.clamp(Math.round(w * .35F), 272, 312);
		float x = Math.round((p.ancho - w) / 2F), y = Math.round((p.alto - h) / 2F), arriba = y + CAB + M, alto = h - CAB - 2 * M, dx = x + izq + 2 * M, dw = w - izq - 3 * M;
		VentanaPropia.tintar(Tinte.ACERO);
		VentanaPropia.marco(p, x, y, w, h);
		VentanaPropia.cabecera(p, x, y, w, CAB, "tesoro_c", 420, 52);
		VentanaPropia.bajoCabecera(p, x, y + CAB, w);
		long segundos = Math.max(0, this.cuanto("segundos") - this.ventana.lleva() / 1000);
		this.cabecera(p, "base", "Botín", "La base sigue abierta " + (segundos >= 60 ? segundos / 60 + (segundos < 120 ? " minuto y " : " minutos y ") : "") + segundos % 60 + (segundos % 60 == 1 ? " segundo" : " segundos"), x, y, w, salida);
		this.girar();
		this.grande(p, x + M, arriba, izq, alto);
		this.dentro(p, dx, arriba, dw, alto);
		return new float[] {x, y, w, h};
	}

	// ---- La elegida ----

	private void grande(Pintor p, float x, float y, float w, float h) {
		float alto = h - FICHA - 9, bloque = Math.min(alto / 2.5F, w / 2.7F), medio = x + w / 2;
		this.escena = new float[] {x, y, w, alto};
		int luz = this.luz(LUZ);
		Boton b = this.senalada(this.cofre);
		if (b == null) {
			b = this.elegida;
		}
		float pies = tarima(p, x, y, w, alto, medio, bloque, luz);
		if (b != null) {
			ItemStack i = this.objeto(b);
			if (b != this.vista) {
				this.vista = b;
				this.figura = new Figura(i);
			}
			AABB m = this.figura.medidas;
			if (m != null) {
				float lado = 1.35F * bloque / (float) Math.max(Math.max(m.getXsize(), m.getYsize()), m.getZsize()), flota = .12F * bloque + 3 * Mth.sin(Util.getMillis() % 3_600_000 / 700F);
				sombra(p, medio, pies, bloque);
				this.centrada(p, this.figura, x + 1, y + 1, w - 2, alto - 2, medio, pies - flota, lado, AurasPropias.CABECEO, frente(i) + this.vuelta());
			}
		}
		enmarcar(p, x, y, w, alto, luz);
		float fy = y + alto + 9;
		VentanaPropia.hueco(p, x, fy, w, FICHA);
		if (b == null) {
			p.centrado("gruesa_15", "Este cofre está vacío", medio, fy + FICHA / 2 + 5, w - 24, VentanaPropia.SUAVE);
			return;
		}
		int lote = b.marcas.containsKey("lote") ? Integer.parseInt(b.marcas.get("lote")) : 1;
		boolean llena = b.marcas.containsKey("no"), hueco = this.libres() > 0;
		Parrafo.enLinea(p, "gruesa_15", this.objeto(b).getHoverName().getString(), x + 14, fy + 24, w - 28, VentanaPropia.BLANCO, this.ventana.lleva());
		p.desde("fina_12", llena ? "Contiene otros objetos: no puedes llevártelo" : lote == 1 ? "1 unidad" : lote + " unidades", x + 14, fy + 43, w - 28, llena ? VentanaPropia.CORAL : VentanaPropia.SUAVE);
		boolean vale = !llena && hueco && this.cuanto("quedan") > 0;
		this.macizo(p, this.llevar, vale ? Color.ORO : Color.GRIS, hueco ? "Llevarme esta pila" : "Tu inventario está lleno", x + 12, fy + FICHA - 54, w - 24, 43);
	}

	private int libres() {
		LocalPlayer yo = Minecraft.getInstance().player;
		int n = 0;
		for (int k = 0; yo != null && k < Inventory.INVENTORY_SIZE; k++) {
			n += yo.getInventory().getItem(k).isEmpty() ? 1 : 0;
		}
		return n;
	}

	// ---- Lo que hay, y lo que ya se ha llevado ----

	private void dentro(Pintor p, float x, float y, float w, float h) {
		float abajo = 84, cabe = h - abajo - 11 - TITULO, lado = Math.min((w - (POR_FILA - 1) * AIRE) / POR_FILA, 46), paso = (w - lado) / (POR_FILA - 1), cy = y + TITULO;
		int n = this.cofre.size(), filas = Math.max((int) ((cabe + AIRE) / (lado + AIRE)), Math.ceilDiv(n, POR_FILA));
		String cuantos = n == 1 ? "1 pila" : n + " pilas";
		float an = p.mide("fina_12", cuantos);
		VentanaPropia.seccion(p, "En el cofre hay", x, y + 12, w - an - 10);
		p.texto("fina_12", cuantos, x + w - an, y + 12, VentanaPropia.SUAVE);
		this.sobra = Math.max(0, filas * (lado + AIRE) - AIRE - cabe);
		this.bajado = Mth.clamp(this.bajado, 0, this.sobra);
		boolean corre = this.sobra > .5F;
		if (corre) {
			p.recortar(x - 2, cy - 1, w + 4, cabe + 2);
		}
		float ex = 0, ey = -1000;
		for (int k = 0; k < filas * POR_FILA; k++) {
			float cx = x + k % POR_FILA * paso, fy = cy + k / POR_FILA * (lado + AIRE) - this.bajado;
			if (fy + lado <= cy || fy >= cy + cabe) {
				continue;
			}
			if (k >= n) {
				hueco(p, cx, fy, lado, 0, false);
				continue;
			}
			if (this.cofre.get(k) != this.elegida) {
				this.casilla(p, this.cofre.get(k), this.objeto(this.cofre.get(k)), cx, fy, lado, true);
			} else { // La última: sale por delante de las demás.
				ex = cx;
				ey = fy;
			}
		}
		if (ey > cy - lado) {
			this.casilla(p, this.elegida, this.objeto(this.elegida), ex, ey, lado, true);
		}
		if (corre) {
			p.sinRecortar();
		}
		float by = y + h - abajo, medida = abajo - TITULO - 6;
		int quedan = this.cuanto("quedan");
		String dice = quedan == 1 ? "Puedes llevarte 1 pila más" : "Puedes llevarte " + quedan + " pilas más";
		float ad = p.mide("fina_12", dice);
		VentanaPropia.seccion(p, "Tu botín", x, by + 12, w - ad - 10);
		p.texto("fina_12", dice, x + w - ad, by + 12, VentanaPropia.ORO);
		float cada = (w - (SACOS - 1) * 8) / SACOS;
		for (int k = 0; k < SACOS; k++) {
			float cx = x + k * (cada + 8), sy = by + TITULO;
			VentanaPropia.hueco(p, cx, sy, cada, medida);
			if (k < this.sacos.size()) {
				Boton b = this.sacos.get(k);
				int lote = b.marcas.containsKey("lote") ? Integer.parseInt(b.marcas.get("lote")) : 1;
				p.objeto(this.objeto(b), cx + cada / 2, sy + medida / 2, 36);
				if (lote > 1) {
					p.contorno("gruesa_13", String.valueOf(lote), cx + cada / 2 + 17, sy + medida - 9, 1.2F, 0xFFFFFFFF);
				}
			} else {
				p.centrado("gruesa_18", String.valueOf(k + 1), cx + cada / 2, sy + medida / 2 + 6.5F, cada, VentanaPropia.LINEA);
			}
		}
	}

	@Override
	boolean rueda(float cuanto) {
		this.bajado = Mth.clamp(this.bajado - 34 * cuanto, 0, this.sobra);
		return this.sobra > .5F;
	}
}
