package gg.calvos.craft.cliente;

import com.mojang.math.Transformation;
import gg.calvos.craft.Precio;
import gg.calvos.craft.cliente.VentanaPropia.Boton;
import gg.calvos.craft.juego.Texto;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.component.DataComponents;
import net.minecraft.util.ARGB;
import net.minecraft.util.Mth;
import net.minecraft.util.Util;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.ResolvableProfile;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/**
 * Una tumba (juego/MenuTumba.java). A la izquierda, tal como es en el juego, de noche; a la derecha, lo que guarda.
 * De lejos se ve dónde está, y su dueño puede viajar hasta ella, dejarla abierta a todos o eliminarla. Junto a ella se recogen los objetos, y bajo la lápida sale el inventario, para hacerles sitio.
 */
final class TumbaPropia extends MenuPropio {
	/** El rótulo de un apartado, lo que hay entre dos y entre dos casillas, y los botones de abajo con el texto que llevan encima. */
	private static final float NOMBRE = 23, ENTRE = 11, AIRE = 4, BOTON = 42, TEXTO = 30;
	private static final int POR_FILA = 9, FILAS = 4;
	/** Lo que mide la franja que dice dónde está. */
	private static final float LUGAR = 62;
	/** Las llamas de las velas, en 1/16 de bloque desde el centro de la pieza: VELAS, en herramientas/generar_tumba.py. */
	private static final float[][] LLAMAS = {{-4, -2, 2.2F}, {-2.4F, -3.2F, .4F}, {-2.1F, -3.7F, 3.9F}};
	/** La cabeza, sobre la losa y algo torcida, como la coloca generar_tumba.py. */
	private static final Transformation ENCIMA = new Transformation(
		new Vector3f(0, .525F, -.3375F), new Quaternionf().rotateY(9 * Mth.DEG_TO_RAD).rotateX(-5 * Mth.DEG_TO_RAD).rotateZ(-5 * Mth.DEG_TO_RAD), new Vector3f(.56F), new Quaternionf()
	);
	/** Lo que llevaba puesto, en su orden: su silueta cuando no hay nada. */
	private static final String[] CUERPO = {"helmet", "chestplate", "leggings", "boots", "shield"};
	private static final int ESTRELLAS = 26, LUCIERNAGAS = 9, CIELO = 0xFF0A1030, CIELO2 = 0xFF2C3A74, PRADO = 0xFF1B3226, PRADO2 = 0xFF0C1714, LUNA = 0xFF8FA6E8, VELA = 0xFFFFB450;

	/** Lo que se pregunta antes de hacerlo, y cómo. */
	private enum Pregunta {
		ABRIR("¿Abrirla a todos?", "Cualquiera podrá recoger tus objetos. No podrás volver a protegerla.", "No, mantenerla protegida", "Sí, abrirla a todos"),
		ELIMINAR("¿Eliminar tu tumba?", "Tus objetos caerán al suelo: cualquiera podrá recogerlos durante cinco minutos.", "No, conservarla", "Sí, eliminarla"),
		SOLTAR("¿Soltar los objetos?", "La tumba se rompe y los objetos caen al suelo: cualquiera podrá recogerlos.", "No, conservarlos", "Sí, soltarlos");

		final String titulo, que, no, si, clave = this.name().toLowerCase(Locale.ROOT);

		Pregunta(String titulo, String que, String no, String si) {
			this.titulo = titulo;
			this.que = que;
			this.no = no;
			this.si = si;
		}
	}

	private final boolean cerca, protegida;
	private final Figura losa, cabeza;
	private Pregunta pregunta;
	private Boton viajar, abrir, eliminar, soltar, recoger, no, si;
	private final List<Boton> mios = new ArrayList<>();
	private float bajado, sobra;
	private final Parrafo texto = new Parrafo();

	TumbaPropia(VentanaPropia ventana, Map<String, String> marcas) {
		super(ventana, marcas);
		this.cerca = this.hay("cerca");
		this.protegida = this.hay("protegida");
		this.losa = new Figura(objeto("tumba/" + (this.protegida ? "tumba" : "tumba_abierta")));
		ItemStack c = new ItemStack(this.protegida ? Items.PLAYER_HEAD : Items.SKELETON_SKULL);
		LocalPlayer yo = Minecraft.getInstance().player;
		if (this.protegida && yo != null) {
			c.set(DataComponents.PROFILE, this.hay("de") ? ResolvableProfile.createUnresolved(this.marcas.get("de")) : ResolvableProfile.createResolved(yo.getGameProfile()));
		}
		this.cabeza = new Figura(c, ItemDisplayContext.FIXED, ENCIMA);
	}

	/** Los de aquí: solo se pueden crear con la ventana ya hecha. */
	private void preparar() {
		if (this.viajar != null) {
			return;
		}
		this.viajar = this.nuevo("Viajar", () -> {
			if (this.cuanto("monedas") < this.cuanto("ofrece_viajar") || this.seguro) {
				this.tocar("viajar", 0);
			} else {
				this.seguro = true;
			}
		});
		this.abrir = this.nuevo("Abrirla a todos", () -> this.preguntar(Pregunta.ABRIR));
		this.eliminar = this.nuevo("Eliminarla", () -> this.preguntar(Pregunta.ELIMINAR));
		this.soltar = this.nuevo("Soltar los objetos", () -> this.preguntar(Pregunta.SOLTAR));
		this.recoger = this.nuevo("Recoger los objetos", () -> this.tocar("recoger", 0));
		this.no = this.nuevo("No", () -> this.preguntar(null));
		this.si = this.nuevo("Sí", () -> this.tocar(this.pregunta.clave, 0));
		if (this.cerca) {
			for (int n = 0; n < Inventory.INVENTORY_SIZE; n++) {
				int cual = n;
				this.mios.add(this.nuevo("Soltar", () -> this.tocar("soltar_mio", cual)));
			}
		}
	}

	private void preguntar(Pregunta cual) {
		this.pregunta = cual;
		this.seguro = false;
	}

	@Override
	boolean alPulsar(Boton b) {
		if (this.cerca) {
			this.tocar(b.marcas.get("pieza"), 0);
		}
		return true;
	}

	@Override
	float[] dibujar(Pintor p, Boton salida) {
		this.preparar();
		int w = Math.min(p.ancho - 32, ANCHO), h = Math.min(p.alto - 24, ALTO), izq = Math.clamp(Math.round(w * .375F), 290, 336);
		float x = Math.round((p.ancho - w) / 2F), y = Math.round((p.alto - h) / 2F), arriba = y + CAB + M, alto = h - CAB - 2 * M, dx = x + izq + 2 * M, dw = w - izq - 3 * M;
		VentanaPropia.tintar(Tinte.NOCHE);
		VentanaPropia.marco(p, x, y, w, h);
		if (this.hay("monedas")) {
			VentanaPropia.cabecera(p, x, y, w, CAB, "noche", 718, 66); // Con la luna más a la izquierda: las monedas la taparían.
		} else {
			VentanaPropia.cabecera(p, x, y, w, CAB, "noche_c", 420, 52);
		}
		VentanaPropia.bajoCabecera(p, x, y + CAB, w);
		this.cabecera(p, "tumba", VentanaPropia.plano(this.ventana.getTitle()), this.estado(), x, y, w, salida);
		this.girar();
		if (this.cerca) {
			float lado = (izq - (POR_FILA - 1) * AIRE) / POR_FILA, mio = NOMBRE + FILAS * lado + (FILAS - 1) * AIRE;
			this.escena(p, x + M, arriba, izq, alto - mio - ENTRE, 0);
			this.inventario(p, x + M, arriba + alto - mio, izq, lado);
		} else {
			this.escena(p, x + M, arriba, izq, alto, LUGAR);
			this.lugar(p, x + M, arriba + alto - LUGAR, izq);
		}
		this.dentro(p, dx, arriba, dw, alto - BOTON - TEXTO - 2 * 10);
		this.botones(p, dx, arriba + alto - BOTON - TEXTO - 10, dw);
		return new float[] {x, y, w, h};
	}

	/** Quién puede abrirla y, si es por un tiempo, cuánto queda. */
	private String estado() {
		String quien = this.hay("de") ? this.marcas.get("de") : null;
		if (!this.protegida) {
			return "Sin protección: cualquiera puede abrirla";
		}
		String solo = quien == null ? "Solo tú puedes abrirla" : "Solo puede abrirla " + quien;
		int segundos = this.cuanto("protegida");
		if (segundos < 0) {
			return solo;
		}
		long quedan = Math.max(0, segundos - this.ventana.lleva() / 1000), minutos = quedan / 60;
		return solo + (minutos < 1 ? " durante menos de un minuto" : minutos == 1 ? " durante 1 minuto más" : " durante " + minutos + " minutos más");
	}

	// ---- La tumba ----

	/** @param bajo lo que se tapa por abajo */
	private void escena(Pintor p, float x, float y, float w, float h, float bajo) {
		this.escena = new float[] {x, y, w, h - bajo};
		float visto = h - bajo, bloque = Math.min(visto / 1.95F, w / 2.1F), medio = x + w / 2, suelo = y + visto - .36F * bloque, horizonte = suelo - .34F * bloque;
		double t = Util.getMillis() % 3_600_000 / 1000.0;
		p.caja(x - 1, y - 1, w + 2, h + 2, 13, VentanaPropia.FILO);
		p.caja(x, y, w, h, 12, CIELO, CIELO2, false);
		p.recortar(x + 1, y + 1, w - 2, h - 2);
		for (int i = 0; i < ESTRELLAS; i++) {
			float ex = x + w * frac(i * .618F + .13F), ey = y + (horizonte - y) * .9F * frac(i * .377F + .21F), brilla = (float) (.45 + .4 * Math.sin(t * (.6 + i % 5 * .17) + i * 2.3));
			float lado = i % 4 == 0 ? 2.4F : 1.6F;
			p.caja(ex, ey, lado, lado, 0, ARGB.color(Math.round(255 * Math.max(.08F, brilla)), 0xFFE8EEFF));
		}
		// El paisaje de la cabecera, más grande: la luna queda a la derecha de la losa.
		int iw = Math.round(w * 4.6F), ih = Math.round(iw * 216 / 2340F);
		float luna = x + w * .80F;
		p.imagenDe("escena/brillo", luna - ih * .8F, horizonte - ih * 1.42F, Math.round(ih * 1.6F), Math.round(ih * 1.6F), ARGB.color(80, LUNA));
		p.imagenDe("escena/noche", luna - iw * .6245F, horizonte - ih + 1, iw, ih, 0xFFFFFFFF);
		p.caja(x, horizonte, w, y + h - horizonte, 0, PRADO, PRADO2, false);
		p.caja(x, horizonte, w, 14, 0, 0x38000000, 0x00000000, false);
		// Una niebla baja que pasa despacio.
		for (int i = 0; i < 3; i++) {
			float nx = (float) (medio + Math.sin(t * .11 + i * 2.1) * w * .42), ny = horizonte - 6 + 9 * i;
			p.imagenDe("escena/brillo", nx - w * .5F, ny - 16, Math.round(w), 34, ARGB.color(26, 0xFFB8C8F4));
		}
		float vuelta = this.vuelta(), cabeceo = AurasPropias.CABECEO, base = this.losa.medidas == null ? -.5F : (float) this.losa.medidas.minY;
		int lw = Math.round(2.02F * bloque), lh = Math.round(lw * 238 / 640F);
		p.imagenDe("escena/brillo", medio - lw * .6F, suelo - lh * .1F, Math.round(lw * 1.2F), Math.round(lh * 1.3F), 0x90000000);
		p.imagenDe("escena/loma", medio - lw / 2F, suelo - lh * .42F, lw, lh, 0xFFC4CDEA);
		float llama = (float) (.8 + .1 * Math.sin(t * 7.3) + .1 * Math.sin(t * 17.9)), frente = Math.max(0, Mth.cos(vuelta * Mth.DEG_TO_RAD));
		if (this.protegida) {
			int halo = Math.round(1.7F * bloque);
			p.imagenDe("escena/brillo", medio - halo / 2F, suelo - .35F * bloque - halo / 2F, halo, halo, ARGB.color(Math.round(74 * llama), VELA));
		}
		this.pieza(p, this.losa, x, y, w, h, medio, suelo, base, bloque, cabeceo, vuelta);
		this.pieza(p, this.cabeza, x, y, w, h, medio, suelo, base, bloque, cabeceo, vuelta);
		if (this.protegida) {
			for (int i = 0; i < LLAMAS.length; i++) {
				float[] q = cae(LLAMAS[i][0] / 16, LLAMAS[i][1] / 16, LLAMAS[i][2] / 16, medio, suelo, base, bloque, cabeceo, vuelta);
				float luz = (float) (.75 + .15 * Math.sin(t * 7.3 + i * 2.1) + .1 * Math.sin(t * 17.9 + i * 4.7));
				int r = Math.round(.42F * bloque * luz);
				p.imagenDe("escena/brillo", q[0] - r / 2F, q[1] - r / 2F, r, r, ARGB.color(Math.round(150 * frente), VELA));
			}
		}
		for (int i = 0; i < LUCIERNAGAS; i++) {
			float fx = (float) (x + w * (.08 + i * .105) + 9 * Math.sin(t * (.31 + i * .03) + i * 1.9) + 4 * Math.sin(t * .83 + i)), fy = (float) (suelo - .32F * bloque + 30 * Math.sin(t * (.33 + i * .04) + i * 2.7) + 5 * Math.cos(t * 1.1 + i));
			float luz = (float) Math.pow(Math.max(0, Math.sin(t * (.7 + i * .07) + i * 1.3)), 1.5);
			p.imagenDe("escena/brillo", fx - 9, fy - 9, 18, 18, ARGB.color(Math.round(120 * luz), 0xFFD8FF7A));
			p.caja(fx - 1.2F, fy - 1.2F, 2.4F, 2.4F, 1.2F, ARGB.color(Math.round(255 * luz), 0xFFF4FFC0));
		}
		enmarcar(p, x, y, w, h, LUNA);
	}

	private static float frac(float v) {
		return v - (float) Math.floor(v);
	}

	/** A qué distancia y hacia dónde está, o en qué mundo. */
	private void lugar(Pintor p, float x, float y, float w) {
		p.caja(x, y, w, LUGAR, 12, 0xD80A0E24);
		p.caja(x, y, w, 14, 0, 0xD80A0E24);
		p.caja(x, y, w, 1, 0, 0x30FFFFFF);
		String[] q = this.marcas.get("sitio").split("/");
		float gx = Float.parseFloat(q[0]) + .5F, gy = Float.parseFloat(q[1]), gz = Float.parseFloat(q[2]) + .5F, cx = x + 36, cy = y + LUGAR / 2, tx = x + 68;
		LocalPlayer yo = Minecraft.getInstance().player;
		String donde = this.marcas.get("donde");
		boolean aqui = donde.isEmpty() && yo != null;
		if (aqui) {
			donde = "A " + Texto.numero(Math.round((float) Math.sqrt(yo.distanceToSqr(gx, gy, gz)))) + " m";
			p.caja(cx - 22, cy - 22, 44, 44, 22, 0xFF2A3766, 0xFF141B3C, false);
			p.borde(cx - 22, cy - 22, 44, 44, 22, 1.5F, LUNA);
			for (int i = 0; i < 4; i++) {
				p.caja(cx - 1 + 17 * Mth.cos(i * Mth.HALF_PI), cy - 1 + 17 * Mth.sin(i * Mth.HALF_PI), 2, 2, 1, 0x90FFFFFF);
			}
			// Hacia arriba es hacia delante.
			p.flecha(cx, cy, 24, (float) Mth.wrapDegrees(Math.toDegrees(Math.atan2(-(gx - yo.getX()), gz - yo.getZ())) - yo.getYRot()), VentanaPropia.ORO);
		} else {
			p.objeto(new ItemStack(Items.RECOVERY_COMPASS), cx, cy, 34);
		}
		p.desde("gruesa_18", donde, tx, y + 29, w - 78, 0xFFFFFFFF);
		p.desde("fina_12", "X " + q[0] + "   Y " + q[1] + "   Z " + q[2], tx, y + 47, w - 78, VentanaPropia.ACOMPANA);
	}

	/** El del jugador, para hacer sitio sin cerrar la tumba. */
	private void inventario(Pintor p, float x, float y, float w, float lado) {
		LocalPlayer yo = Minecraft.getInstance().player;
		if (yo == null) {
			return;
		}
		int libres = 0;
		for (int n = 0; n < Inventory.INVENTORY_SIZE; n++) {
			ItemStack i = yo.getInventory().getItem(n);
			libres += i.isEmpty() ? 1 : 0;
			float cx = x + n % POR_FILA * (lado + AIRE), cy = y + NOMBRE + (n < POR_FILA ? FILAS - 1 : n / POR_FILA - 1) * (lado + AIRE);
			if (i.isEmpty()) {
				hueco(p, cx, cy, lado, 0, false);
			} else {
				this.casilla(p, this.mios.get(n), i, cx, cy, lado, true);
			}
		}
		this.titulo(p, "Tu inventario", libres == 0 ? "Sin huecos libres" : libres == 1 ? "1 hueco libre" : libres + " huecos libres", x, y, w, libres == 0 ? VentanaPropia.CORAL : VentanaPropia.SUAVE);
	}

	// ---- Lo que guarda ----

	private void titulo(Pintor p, String t, String cuantos, float x, float y, float w, int color) {
		float ancho = p.mide("fina_12", cuantos);
		VentanaPropia.seccion(p, t, x, y + 12, w - ancho - 10);
		p.texto("fina_12", cuantos, x + w - ancho, y + 12, color);
	}

	private void dentro(Pintor p, float x, float y, float w, float h) {
		List<Boton> todos = this.piezas(), sueltos = todos.stream().filter(b -> b.marcas.containsKey("dentro")).toList();
		int filas = Math.max(FILAS, Math.ceilDiv(sueltos.size(), POR_FILA));
		float lado = Math.min(44, Math.min((w - (POR_FILA - 1) * AIRE) / POR_FILA, (h - 2 * NOMBRE - ENTRE - (FILAS - 1) * AIRE) / (FILAS + 1)));
		// Las casillas ocupan todo el ancho, aunque midan menos.
		float paso = (w - lado) / (POR_FILA - 1), cy = y + NOMBRE;
		VentanaPropia.seccion(p, this.hay("de") ? "Llevaba puesto" : "Llevabas puesto", x, y + 12, 4 * paso + lado);
		for (int i = 0; i < CUERPO.length; i++) {
			float cx = x + i * paso;
			String cual = String.valueOf(i);
			Boton b = todos.stream().filter(q -> cual.equals(q.marcas.get("puesto"))).findFirst().orElse(null);
			if (b != null) {
				this.casilla(p, b, this.objeto(b), cx, cy, lado, this.cerca);
			} else {
				hueco(p, cx, cy, lado, 0, false);
				p.imagenDe("sprites/contenedor/slot/" + CUERPO[i], cx + lado * .15F, cy + lado * .15F, Math.round(lado * .7F), 0x50FFFFFF);
			}
		}
		this.experiencia(p, x + 5 * paso, y, w - 5 * paso, lado);
		cy += lado + ENTRE;
		int n = todos.size();
		this.titulo(p, "Dentro hay", n == 1 ? "1 objeto en total" : n + " objetos en total", x, cy, w, VentanaPropia.SUAVE);
		cy += NOMBRE;
		float cabe = y + h - cy, largo = filas * lado + (filas - 1) * AIRE;
		this.sobra = Math.max(0, largo - cabe);
		this.bajado = Mth.clamp(this.bajado, 0, this.sobra);
		boolean corre = this.sobra > .5F;
		if (corre) {
			p.recortar(x - 2, cy - 1, w + 4, cabe + 2);
		}
		for (int i = 0; i < filas * POR_FILA; i++) {
			float cx = x + i % POR_FILA * paso, fy = cy + i / POR_FILA * (lado + AIRE) - this.bajado;
			if (fy + lado <= cy || fy >= cy + cabe) {
				continue;
			}
			if (i < sueltos.size()) {
				this.casilla(p, sueltos.get(i), this.objeto(sueltos.get(i)), cx, fy, lado, this.cerca);
			} else {
				hueco(p, cx, fy, lado, 0, false);
			}
		}
		if (corre) {
			p.sinRecortar();
		}
	}

	private void experiencia(Pintor p, float x, float y, float w, float lado) {
		int puntos = this.cuanto("experiencia");
		VentanaPropia.seccion(p, "Experiencia", x, y + 12, w);
		float cy = y + NOMBRE, medio = cy + lado / 2;
		VentanaPropia.hueco(p, x, cy, w, lado);
		p.objeto(new ItemStack(Items.EXPERIENCE_BOTTLE), x + 24, medio, 30);
		if (puntos > 0) {
			p.desde("gruesa_15", Texto.numero(puntos), x + 46, medio + 5.5F, w - 54, 0xFFA6F08A);
		} else {
			p.desde("fina_12", "No guarda", x + 46, medio + 4.5F, w - 54, VentanaPropia.SUAVE);
		}
	}

	@Override
	boolean rueda(float cuanto) {
		this.bajado = Mth.clamp(this.bajado - 34 * cuanto, 0, this.sobra);
		return this.sobra > .5F;
	}

	// ---- Lo que se puede hacer ----

	private void botones(Pintor p, float x, float y, float w) {
		float by = y + TEXTO + 10;
		if (this.pregunta != null) {
			p.texto("gruesa_13", this.pregunta.titulo, x, y + 11, VentanaPropia.CORAL);
			Parrafo.enLinea(p, "fina_12", this.pregunta.que, x, y + 28, w, VentanaPropia.BLANCO, this.ventana.lleva());
			float mitad = (w - 10) / 2;
			this.macizo(p, this.no, Color.OTRO, this.pregunta.no, x, by, mitad, BOTON);
			this.macizo(p, this.si, Color.ROJO, this.pregunta.si, x + mitad + 10, by, mitad, BOTON);
			return;
		}
		int precio = this.cuanto("ofrece_viajar"), monedas = this.cuanto("monedas");
		boolean viaja = this.hay("ofrece_viajar"), abre = this.hay("ofrece_abrir"), elimina = this.hay("ofrece_eliminar"), suelta = this.hay("ofrece_soltar");
		this.texto.pintar(p, this.seguro ? "Aparecerás junto a tu tumba. Te quedarán ¤" + Texto.numero(monedas - precio) + "."
			: this.cerca ? "Haz clic en un objeto para recogerlo. Si no te cabe, haz clic en uno de tu inventario para soltarlo al suelo."
			: viaja ? "La brújula de tu inventario señala hacia ella. Acércate y haz clic en la lápida para recoger tus objetos."
			: "Solo se puede recoger lo que guarda junto a ella.", x, y, w, 2, true, VentanaPropia.BLANCO);
		float otro = (w - 20) * .27F;
		int demas = (abre ? 1 : 0) + (elimina ? 1 : 0) + (suelta ? 1 : 0);
		float grande = w - demas * (otro + 10);
		if (viaja) {
			boolean falta = monedas < precio;
			String cuesta = "¤" + Texto.numero(precio);
			this.macizo(p, this.viajar, this.seguro ? Color.VERDE : falta ? Color.GRIS : Color.ORO, this.seguro ? Precio.boton(CONFIRMA, cuesta) : Precio.boton("Viajar", cuesta), x, by, grande, BOTON);
		} else if (this.cerca) {
			this.macizo(p, this.recoger, Color.ORO, "Recoger los objetos", x, by, grande, BOTON);
		} else {
			return;
		}
		float cx = x + grande + 10;
		if (abre) {
			this.macizo(p, this.abrir, Color.OTRO, "Abrirla a todos", cx, by, otro, BOTON);
			cx += otro + 10;
		}
		if (elimina) {
			this.macizo(p, this.eliminar, Color.ROJO, "Eliminarla", cx, by, otro, BOTON);
		} else if (suelta) {
			this.macizo(p, this.soltar, Color.ROJO, "Soltarlos", cx, by, otro, BOTON);
		}
	}
}
