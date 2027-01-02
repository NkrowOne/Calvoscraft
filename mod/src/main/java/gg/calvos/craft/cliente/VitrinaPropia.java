package gg.calvos.craft.cliente;

import com.mojang.math.Transformation;
import gg.calvos.craft.CalvosCraft;
import gg.calvos.craft.Matiz;
import gg.calvos.craft.Precio;
import gg.calvos.craft.cliente.VentanaPropia.Boton;
import java.util.List;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.entity.state.ItemDisplayEntityRenderState;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.util.ARGB;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.util.Mth;
import net.minecraft.util.Util;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.AABB;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/**
 * Lo que comparten las ventanas de «Mi colección» (juego/VentanaColeccion.java): a la izquierda, el propio jugador con lo que mira puesto, que gira al arrastrarlo;
 * a la derecha, todas las piezas. La que se señala se ve puesta antes de elegirla, también las que aún no se tienen.
 */
abstract class VitrinaPropia {
	static final int ANCHO = 880, ALTO = 500, CAB = 54, M = 14, AIRE = 7;
	/** Lo que mide la tarima, en bloques. */
	static final float TARIMA = 2.3F;
	/** Lo que tarda en pasar de una pieza a otra, en milisegundos. */
	static final float CAMBIA = 220;
	/** Hacia dónde está vuelto, en grados. Se conserva al ponerse algo o comprarlo, que abre la ventana otra vez. */
	static float giro;
	private static float impulso;
	private static long ultima;

	final VentanaPropia ventana;
	final Map<String, String> marcas;
	Boton elegida;
	/** Ya ha hecho un clic en comprar. */
	boolean seguro;
	private boolean cogido;
	/** Lo que se balancea sola una pieza, en grados, hasta que alguien la gira. */
	private float vaiven;
	private boolean movida;
	float[] escena = {0, 0, 0, 0};
	/** Cómo se consigue la que se mira, o para qué sirve. */
	final Parrafo explicacion = new Parrafo();

	/** Si es lo que ha contestado el servidor a un clic en la de antes: sigue por donde iba. Recién abierta, empieza por el principio y de frente. */
	final boolean sigue = Util.getMillis() - ultima < 1500;

	VitrinaPropia(VentanaPropia ventana, Map<String, String> marcas) {
		this.ventana = ventana;
		this.marcas = marcas;
		if (!this.sigue) {
			giro = impulso = 0;
		}
	}

	/** @return la que toca, o null si la ventana no es de estas */
	static VitrinaPropia de(VentanaPropia v, Map<String, String> marcas) {
		return marcas.containsKey("menu") ? MenuPropio.de(v, marcas) : marcas.containsKey("auras") ? new AurasPropias(v, marcas) : marcas.containsKey("coleccion") ? new MiColeccionPropia(v, marcas) : ColeccionPropia.cual(marcas) != null ? new ColeccionPropia(v, marcas) : null;
	}

	/** @return dónde queda el panel */
	abstract float[] pintar(Pintor p, Boton salida);

	final List<Boton> piezas() {
		return this.ventana.botones().stream().filter(b -> b.marcas.containsKey("pieza")).toList();
	}

	static String nombre(Boton b) {
		return VentanaPropia.plano(b.getMessage());
	}

	static boolean en(Boton b, String estado) {
		return estado.equals(b.marcas.get("estado"));
	}

	static int color(Boton b) {
		return 0xFF000000 | Integer.parseInt(b.marcas.get("color"));
	}

	/** Su color para el nombre, aclarado lo justo si es oscuro: la ficha también lo es. */
	static int letra(Boton b) {
		int color = color(b);
		float luz = (.2126F * ARGB.red(color) + .7152F * ARGB.green(color) + .0722F * ARGB.blue(color)) / 255;
		return luz >= .5F || Matiz.tiene(color) ? color : ARGB.srgbLerp((.5F - luz) / (1 - luz), color, 0xFFFFFFFF);
	}

	// ---- Lo que se pulsa ----

	boolean pulsar(Boton b) {
		if (b.marcas.containsKey("pieza")) {
			if (b != this.elegida) {
				this.elegida = b;
				this.seguro = false;
				return true;
			}
		} else if (!b.marcas.containsKey("hacer")) {
			return false;
		}
		// El botón grande, u otro clic en la elegida.
		if (this.elegida.marcas.containsKey("confirma") && !this.elegida.marcas.containsKey("falta") && !this.seguro) {
			this.seguro = true;
		} else if (!this.elegida.marcas.containsKey("informa")) {
			this.elegida.elegir();
		}
		return true;
	}

	boolean coger(float x, float y) {
		float[] q = this.escena;
		this.cogido = x >= q[0] && x < q[0] + q[2] && y >= q[1] && y < q[1] + q[3];
		if (this.cogido && !this.movida) {
			giro += this.vaiven;
			this.movida = true;
		}
		return this.cogido;
	}

	boolean arrastrar(float cuanto) {
		if (this.cogido) {
			giro += cuanto * .9F;
			impulso = cuanto * .9F;
		}
		return this.cogido;
	}

	/** Lo que se ha movido el ratón con algo cogido. */
	boolean arrastrar(float dx, float dy) {
		return this.arrastrar(dx);
	}

	void soltar() {
		this.cogido = false;
	}

	/** Intro en una casilla suya. @return si ya ha hecho algo */
	boolean intro() {
		return false;
	}

	/** @return si la rueda ha movido algo suyo */
	boolean rueda(float cuanto) {
		return false;
	}

	// ---- El dibujo ----

	/** Al abrir, la que se pide, la que se lleva o la primera. @return la que se ve: la que se señala o, si no, la elegida */
	final Boton mira(List<Boton> l, String pedida) {
		if (this.elegida == null) {
			this.elegida = l.stream().filter(b -> b.marcas.get("pieza").equals(pedida)).findFirst().or(() -> l.stream().filter(b -> en(b, "EN_USO")).findFirst())
				.or(() -> l.stream().filter(b -> !en(b, "FALTA")).findFirst()).orElse(l.getFirst());
		}
		Boton b = this.senalada(l);
		return b == null ? this.elegida : b;
	}

	/** La que está bajo el ratón, o null. */
	Boton senalada(List<Boton> l) {
		return !this.ventana.apunta() ? null : l.stream().filter(b -> b.isMouseOver(this.ventana.ratonX * this.ventana.medida(), this.ventana.ratonY * this.ventana.medida())).findFirst().orElse(null);
	}

	/** Si es la elegida o, donde se eligen dos cosas, una de ellas. */
	boolean es(Boton b) {
		return b == this.elegida;
	}

	/** Lo que sobresale una entre las demás: 1, la elegida. De una a otra pasa poco a poco. */
	final float destaca(Boton b) {
		return b.elegido < 0 ? this.es(b) ? 1 : 0 : b.elegido;
	}

	/** Lo que crece por cada lado la tarjeta elegida. */
	static final float SALE = 3;

	/** Un color, con la luz justa para que se lea encima en blanco. */
	static int encendido(int color) {
		float luz = (.2126F * ARGB.red(color) + .7152F * ARGB.green(color) + .0722F * ARGB.blue(color)) / 255;
		return ARGB.srgbLerp(Math.clamp(1 - .42F / luz, .06F, .6F), ARGB.opaque(color), 0xFF0A1026);
	}

	/** La marca de lo que ya está hecho o puesto. */
	static void hecho(Pintor p, float cx, float cy, float lado) {
		p.caja(cx - lado / 2, cy - lado / 2, lado, lado, lado / 2, 0xFF1E7A43);
		p.borde(cx - lado / 2, cy - lado / 2, lado, lado, lado / 2, 1, 0xFF9AF0B4);
		p.icono("hecho", cx, cy, Math.round(lado * .55F), 0xFFFFFFFF);
	}

	/** El fondo de una tarjeta de ese color. La elegida sale hacia delante: más clara, de su color y con una sombra blanda. @param arriba y abajo, los suyos mientras no lo es. @param filo el de su borde. @param e cuánto destaca */
	static void carta(Pintor p, float x, float y, float w, float h, float radio, int color, int arriba, int abajo, int filo, float e) {
		if (e > .02F) {
			p.velo(x - 15, y - 9, w + 30, h + 28, ARGB.color(Math.round(230 * e), 0xFF000000));
		}
		int luz = encendido(color);
		p.caja(x, y + 2, w, h, radio, 0x70000000);
		p.caja(x, y, w, h, radio, ARGB.srgbLerp(e, arriba, ARGB.srgbLerp(.16F, luz, 0xFFFFFFFF)), ARGB.srgbLerp(e, abajo, ARGB.srgbLerp(.34F, luz, 0xFF0A1026)), false);
		p.caja(x + radio, y + 1, w - 2 * radio, 1, 0, ARGB.srgbLerp(e, 0x30FFFFFF, 0xA0FFFFFF));
		p.borde(x, y, w, h, radio, 1, ARGB.srgbLerp(e, filo, ARGB.srgbLerp(.42F, luz, 0xFFFFFFFF)));
	}

	/** El nombre de lo que se mira: con la letra grande; si no cabe, con la siguiente, y si tampoco, se desliza. */
	final void grande(Pintor p, String t, float x, float base, float w) {
		if (p.mide("gruesa_18", t) * .88F <= w) {
			p.desde("gruesa_18", t, x, base, w, VentanaPropia.BLANCO);
		} else {
			Parrafo.enLinea(p, "gruesa_15", t, x, base - 1, w, VentanaPropia.BLANCO, this.ventana.lleva());
		}
	}

	final void cabecera(Pintor p, String figura, String titulo, float x, float y, float w, List<Boton> l, Boton salida) {
		// Una de serie no se ha conseguido: no cuenta.
		List<Boton> cuentan = l.stream().filter(b -> !b.marcas.containsKey("serie")).toList();
		this.cabecera(p, figura, titulo, this.marcas.containsKey("van") ? "Has reunido " + this.marcas.get("van") + " de " + this.marcas.get("todos") : "Tienes " + cuentan.stream().filter(b -> !en(b, "FALTA")).count() + " de " + cuentan.size(), x, y, w, salida);
	}

	/** @param dice lo que se lee bajo el nombre mientras el servidor no conteste nada */
	final void cabecera(Pintor p, String figura, String titulo, String dice, float x, float y, float w, Boton salida) {
		float der = x + w - M, izq = x + 16;
		if (salida != null) {
			// Como en las demás ventanas: la flecha, a la izquierda; el aspa, a la derecha.
			boolean vuelve = salida.marcas.containsKey("volver");
			float sx = vuelve ? izq : der - 32, k = salida.hundido;
			salida.visible = true;
			this.ventana.colocar(salida, sx, y + 11, 32, 32);
			p.caja(sx + k, y + 11 + k, 32 - 2 * k, 32 - 2 * k, 8, ARGB.srgbLerp(salida.sobre, 0x90081024, 0xC8081024));
			p.borde(sx + k, y + 11 + k, 32 - 2 * k, 32 - 2 * k, 8, 1, ARGB.srgbLerp(salida.sobre, 0x38FFFFFF, 0xA0FFFFFF));
			p.icono(vuelve ? "flecha" : "cerrar", sx + 16, y + 27, 14, 0xFFFFFFFF);
			izq += vuelve ? 44 : 0;
			der -= vuelve ? 0 : 42;
		}
		if (figura.startsWith("vecino/")) {
			p.imagenDe(figura, izq - 2, y - 1, 54, 0xFFFFFFFF);
		} else {
			p.figura(figura, izq, y + 3, 48);
		}
		float libre = der - izq - 60;
		if (this.marcas.containsKey("monedas")) {
			int monedas = Integer.parseInt(this.marcas.get("monedas"));
			float ancho = Monedas.todo(monedas, 22);
			p.caja(der - ancho - 20, y + 10, ancho + 20, 34, 9, 0x70081024);
			Monedas.pintar(p, monedas, der - 10, y + 38, 22, 0);
			libre -= ancho + 34;
		}
		p.desde("gruesa_18", titulo, izq + 60, y + 26, libre, 0xFFFFFFFF);
		String contesta = this.marcas.get("dice");
		Parrafo.enLinea(p, "fina_12", contesta != null ? contesta : dice, izq + 60, y + 43, libre, contesta != null ? VentanaPropia.ORO : VentanaPropia.ACOMPANA, this.ventana.lleva());
	}

	/** Después de soltarlo sigue un poco y se para; si ya estaba quieto en la mano, no. Una vez por fotograma. */
	final void girar() {
		long ahora = Util.getMillis();
		float paso = Math.min(60, ahora - ultima) / 16F;
		ultima = ahora;
		if (!this.cogido) {
			giro += impulso * paso;
		}
		impulso *= (float) Math.pow(this.cogido ? .6 : .88, paso);
	}

	/** @return hacia dónde está vuelta una pieza, en grados */
	final float vuelta() {
		this.vaiven = this.movida ? 0 : 24 * Mth.sin(Util.getMillis() % 3_600_000 / 2400F);
		return giro + this.vaiven;
	}

	/** El fondo con la ciudad y la luz, y la tarima. Deja recortado lo que se dibuje después, hasta {@link #enmarcar}. @return dónde se pisa */
	static float tarima(Pintor p, float x, float y, float w, float h, float bloque, int luz) {
		return tarima(p, x, y, w, h, x + w / 2, bloque, luz);
	}

	/** @param medio dónde está la tarima */
	static float tarima(Pintor p, float x, float y, float w, float h, float medio, float bloque, int luz) {
		float tw = TARIMA * bloque, th = tw * 146 / 512, pies = y + h - th * .72F - 26;
		ciudad(p, x, y, w, h, medio, pies - .28F * bloque, pies, bloque, luz);
		podio(p, medio, pies, bloque, luz);
		return pies;
	}

	/** La tarima, con su reflejo en el suelo. */
	static void podio(Pintor p, float medio, float pies, float bloque, int luz) {
		float tw = TARIMA * bloque, th = tw * 146 / 512, pulso = .5F + .5F * Mth.sin(Util.getMillis() / 900F);
		p.imagenDe("escena/brillo", medio - tw * .78F, pies - th * .1F, Math.round(tw * 1.56F), Math.round(th * 1.5F), ARGB.color(96, luz));
		p.imagenDe("escena/tarima", medio - tw / 2, pies - th * .28F, Math.round(tw), Math.round(th), ARGB.srgbLerp(.28F, 0xFFD8DCF0, luz));
		p.imagenDe("escena/tarima_luz", medio - tw / 2, pies - th * .28F, Math.round(tw), Math.round(th), ARGB.srgbLerp(.25F + .2F * pulso, luz, 0xFFFFFFFF));
		p.imagenDe("escena/brillo", medio - tw * .42F, pies - th * .36F, Math.round(tw * .84F), Math.round(th * .72F), ARGB.color(Math.round(70 + 40 * pulso), luz));
	}

	/** El fondo de una escena: la ciudad, el suelo y la luz. Deja recortado lo que se dibuje después, hasta {@link #enmarcar}. @param suelo dónde está el horizonte. @param pies dónde pisa quien esté en ella */
	static void ciudad(Pintor p, float x, float y, float w, float h, float medio, float suelo, float pies, float bloque, int luz) {
		fondo(p, "ciudad", .716F, x, y, w, h, medio, suelo, pies, bloque, luz);
	}

	/** @param cual el paisaje, de gui/escena. @param centro qué parte de él queda en medio, de 0 a 1 */
	static void fondo(Pintor p, String cual, float centro, float x, float y, float w, float h, float medio, float suelo, float pies, float bloque, int luz) {
		p.caja(x - 1, y - 1, w + 2, h + 2, 13, VentanaPropia.FILO);
		p.caja(x, y, w, h, 12, ARGB.srgbLerp(.16F, 0xFF0E1230, luz), ARGB.srgbLerp(.34F, 0xFF141838, luz), false);
		p.recortar(x + 1, suelo, w - 2, Math.max(1, y + h - 1 - suelo));
		p.caja(x, suelo - 14, w, y + h - suelo + 14, 12, ARGB.srgbLerp(.20F, 0xFF12152E, luz), 0xFF0B0E20, false);
		p.sinRecortar();
		p.recortar(x + 1, y + 1, w - 2, h - 2);
		int cw = Math.round(Math.max(w * 2.1F, 780)), ch = Math.round(cw * 72 / 780F);
		p.alfa = .5F;
		p.imagenDe("escena/" + cual, medio - cw * centro, suelo - ch + 1, cw, ch, ARGB.srgbLerp(.35F, 0xFFFFFFFF, luz));
		p.alfa = 1;
		p.caja(x, suelo, w, 1, 0, ARGB.color(70, luz));
		// La luz de detrás y la que cae desde arriba.
		float pulso = .5F + .5F * Mth.sin(Util.getMillis() / 900F);
		int halo = Math.round(3.3F * bloque), foco = Math.round(1.9F * bloque), largo = Math.round(4.4F * bloque);
		p.imagenDe("escena/brillo", medio - halo / 2F, pies - 1.05F * bloque - halo / 2F, halo, halo, ARGB.color(Math.round(110 + 26 * pulso), luz));
		p.imagenDe("escena/brillo", medio - foco / 2F, pies - 2.1F * bloque - largo / 2F, foco, largo, ARGB.color(56, 0xFFFFFFFF));
	}

	/** La sombra de quien pisa la tarima. */
	static void sombra(Pintor p, float medio, float pies, float ancho) {
		p.imagenDe("escena/brillo", medio - ancho / 2, pies - .13F * ancho, Math.round(ancho), Math.round(.26F * ancho), 0xC0000000);
	}

	static void enmarcar(Pintor p, float x, float y, float w, float h, int luz) {
		p.sinRecortar();
		p.borde(x, y, w, h, 12, 1, ARGB.color(120, luz));
	}

	/** Un objeto de los nuestros, por el nombre de su modelo. */
	static ItemStack objeto(String modelo) {
		ItemStack i = new ItemStack(Items.PAPER);
		i.set(DataComponents.ITEM_MODEL, Identifier.fromNamespaceAndPath(CalvosCraft.ID, modelo));
		return i;
	}

	/** El de una pieza que se ve en 3D o a la espalda. */
	static ItemStack suObjeto(Boton b) {
		return objeto(b.marcas.getOrDefault("modelo", b.marcas.get("espalda")));
	}

	private static final Display.RenderState QUIETA = new Display.RenderState(
		Display.GenericInterpolator.constant(Transformation.IDENTITY), Display.BillboardConstraints.FIXED, LightCoordsUtil.FULL_BRIGHT, Display.FloatInterpolator.constant(0), Display.FloatInterpolator.constant(0), -1
	);
	/** Un objeto en 3D, ya preparado, y lo que ocupa, en bloques, o null si no tiene modelo. */
	static final class Figura {
		final AABB medidas;
		private final ItemDisplayEntityRenderState estado = new ItemDisplayEntityRenderState();

		Figura(ItemStack i) {
			this(i, ItemDisplayContext.NONE, QUIETA);
		}

		/** @param como en qué postura, de las que tiene cada objeto. @param sitio dónde va respecto al centro de la pieza */
		Figura(ItemStack i, ItemDisplayContext como, Transformation sitio) {
			this(i, como, new Display.RenderState(
				Display.GenericInterpolator.constant(sitio), Display.BillboardConstraints.FIXED, LightCoordsUtil.FULL_BRIGHT, Display.FloatInterpolator.constant(0), Display.FloatInterpolator.constant(0), -1
			));
		}

		private Figura(ItemStack i, ItemDisplayContext como, Display.RenderState sitio) {
			this.estado.entityType = EntityTypes.ITEM_DISPLAY;
			this.estado.lightCoords = LightCoordsUtil.FULL_BRIGHT;
			Minecraft.getInstance().getItemModelResolver().updateForTopItem(this.estado.item, i, como, Minecraft.getInstance().level, null, 0);
			this.medidas = this.estado.item.isEmpty() ? null : this.estado.item.getModelBoundingBox();
			this.estado.renderState = sitio;
			Directas.aparte(this.estado);
		}
	}

	/** La que se ve y su modelo. */
	private Figura figura;
	private String modelo;

	/** Lo que ocupa esa pieza, en bloques, o null si no tiene modelo. */
	final AABB medidas(String cual) {
		if (!cual.equals(this.modelo)) {
			this.modelo = cual;
			this.figura = new Figura(objeto(cual));
		}
		return this.figura.medidas;
	}

	/** La pieza de {@link #medidas}, apoyada en ese suelo. @param bloque lo que mide un bloque */
	final void pieza(Pintor p, float x, float y, float w, float h, float medio, float suelo, float bloque, float cabeceo) {
		this.pieza(p, x, y, w, h, medio, suelo, bloque, cabeceo, 0);
	}

	/** @param frente cuánto hay que volverla para verla de frente, en grados */
	final void pieza(Pintor p, float x, float y, float w, float h, float medio, float suelo, float bloque, float cabeceo, float frente) {
		if (this.figura.medidas != null) {
			this.pieza(p, this.figura, x, y, w, h, medio, suelo, (float) this.figura.medidas.minY, bloque, cabeceo, frente + this.vuelta());
		}
	}

	/** La pieza de {@link #medidas}, girando sobre su propio centro: los escudos y otros objetos no lo tienen en el origen de su modelo. */
	final void centrada(Pintor p, float x, float y, float w, float h, float medio, float suelo, float bloque, float cabeceo) {
		this.centrada(p, this.figura, x, y, w, h, medio, suelo, bloque, cabeceo, this.vuelta());
	}

	/** @param base a qué altura de la pieza, en bloques desde su centro, toca el suelo. @param vuelta hacia dónde está vuelta */
	final void pieza(Pintor p, Figura f, float x, float y, float w, float h, float medio, float suelo, float base, float bloque, float cabeceo, float vuelta) {
		pieza(this.ventana.lienzo, p, f, x, y, w, h, medio, suelo, base, bloque, cabeceo, vuelta);
	}

	/** La misma, en una pantalla que no es de estas. */
	static void pieza(GuiGraphicsExtractor lienzo, Pintor p, Figura f, float x, float y, float w, float h, float medio, float suelo, float base, float bloque, float cabeceo, float vuelta) {
		f.estado.entityYRot = 180 - vuelta;
		float u = p.unidad(), alto = suelo + base * bloque * Mth.cos(cabeceo * Mth.DEG_TO_RAD);
		int x0 = Math.round(x * u), y0 = Math.round(y * u), x1 = Math.round((x + w) * u), y1 = Math.round((y + h) * u);
		lienzo.pose().pushMatrix();
		lienzo.pose().identity();
		lienzo.entity(f.estado, bloque * u, new Vector3f((medio * u - (x0 + x1) / 2F) / (bloque * u), (alto * u - (y0 + y1) / 2F) / (bloque * u), 0), new Quaternionf().rotateZ(Mth.PI).rotateX(-cabeceo * Mth.DEG_TO_RAD), null, x0, y0, x1, y1);
		lienzo.pose().popMatrix();
	}

	/** La misma, girando sobre su propio centro. */
	final void centrada(Pintor p, Figura f, float x, float y, float w, float h, float medio, float suelo, float bloque, float cabeceo, float vuelta) {
		AABB m = f.medidas;
		float[] va = cae((float) -m.getCenter().x, (float) m.minY, (float) -m.getCenter().z, 0, 0, (float) m.minY, bloque, cabeceo, vuelta);
		this.pieza(p, f, x, y, w, h, medio - va[0], suelo - va[1], (float) m.minY, bloque, cabeceo, vuelta);
	}

	/** Dónde se ve ese punto de una pieza dibujada así, en bloques desde su centro, y cuánto más lejos que él está, en bloques. */
	static float[] cae(float px, float py, float pz, float medio, float suelo, float base, float bloque, float cabeceo, float vuelta) {
		float a = (vuelta - 180) * Mth.DEG_TO_RAD, c = cabeceo * Mth.DEG_TO_RAD, lado = px * Mth.cos(a) + pz * Mth.sin(a), fondo = pz * Mth.cos(a) - px * Mth.sin(a);
		return new float[] {medio - lado * bloque, suelo - ((py - base) * Mth.cos(c) + fondo * Mth.sin(c)) * bloque, fondo};
	}

	/** El jugador, con eso en la cabeza o, con null, sin nada. */
	static AvatarRenderState con(LocalPlayer yo, String gorro) {
		AvatarRenderState s = CapaEspalda.solo(yo);
		if (gorro != null) {
			Minecraft.getInstance().getItemModelResolver().updateForLiving(s.headItem, objeto(gorro), ItemDisplayContext.HEAD, yo);
		}
		return s;
	}

	/** De frente mira hacia el ratón. @see #personaje(Pintor, AvatarRenderState, float, float, float, float, float, float, float, float, float, boolean) */
	final void personaje(Pintor p, String gorro, float x, float y, float w, float h, float medio, float pies, float bloque, float cabeceo) {
		LocalPlayer yo = Minecraft.getInstance().player;
		if (yo != null) {
			this.personaje(p, con(yo, gorro), x, y, w, h, medio, pies, bloque, cabeceo, giro, true);
		}
	}

	/** @param pies dónde pisa; si cae por debajo del sitio, se ve de cintura para arriba. @param bloque lo que mide un bloque. @param cabeceo desde cuántos grados por encima se mira. @param vuelto hacia dónde está vuelto. @param vivo si sigue el ratón con la cabeza */
	final void personaje(Pintor p, AvatarRenderState s, float x, float y, float w, float h, float medio, float pies, float bloque, float cabeceo, float vuelto, boolean vivo) {
		s.bodyRot = 180 + vuelto;
		s.ageInTicks = vivo ? Util.getMillis() % 3_600_000 / 50F : 0;
		float frente = vivo ? Math.max(0, Mth.cos(vuelto * Mth.DEG_TO_RAD)) : 0;
		s.yRot = frente * 28 * (float) Math.atan((this.ventana.ratonX - medio) / 160);
		s.xRot = frente * 18 * (float) Math.atan((this.ventana.ratonY - pies + 1.6F * bloque) / 160);
		float u = p.unidad();
		int x0 = Math.round(x * u), y0 = Math.round(y * u), x1 = Math.round((x + w) * u), y1 = Math.round((y + h) * u);
		this.ventana.lienzo.pose().pushMatrix();
		this.ventana.lienzo.pose().identity();
		this.ventana.lienzo.entity(s, bloque * u, new Vector3f(0, (pies * u - (y0 + y1) / 2F) / (bloque * u), 0), new Quaternionf().rotateZ(Mth.PI).rotateX(-cabeceo * Mth.DEG_TO_RAD), null, x0, y0, x1, y1);
		this.ventana.lienzo.pose().popMatrix();
	}

	/** Lo que se puede hacer con la elegida. */
	final void boton(Pintor p, float x, float y, float w, float h, Boton mira) {
		Boton hacer = this.ventana.botones().stream().filter(b -> b.marcas.containsKey("hacer")).findFirst().orElseThrow();
		// Mientras se señala otra, lo que se podría hacer con ella: al llegar el ratón al botón, vuelve a ser el de la elegida.
		Map<String, String> m = mira.marcas;
		if (this.seguro && mira == this.elegida) {
			this.macizo(p, hacer, Color.VERDE, m.get("confirma").isEmpty() ? CONFIRMA : Precio.boton(CONFIRMA, m.get("confirma")), x, y, w, h);
		} else {
			this.macizo(p, hacer, m.containsKey("falta") || m.containsKey("informa") ? Color.GRIS : en(mira, "EN_USO") ? Color.OTRO : Color.ORO, m.get("texto"), x, y, w, h);
		}
	}

	static final String CONFIRMA = "Confirma con otro clic";

	/** Oro, lo principal; verde, lo que espera el segundo clic; gris, lo que ahora no se puede; rojo, lo que elimina algo; lo demás, del color de la ventana. */
	enum Color {
		ORO, VERDE, GRIS, ROJO, OTRO
	}

	/** Un botón grande en ese sitio. Si lo que dice lleva un precio, va aparte ({@link Precio#boton}). */
	final void macizo(Pintor p, Boton b, Color c, String t, float x, float y, float w, float h) {
		b.visible = true;
		this.ventana.colocar(b, x, y, w, h);
		float s = b.sobre, k = b.hundido;
		int letra = 0xFFFFFFFF, fondo = VentanaPropia.SOMBRA;
		switch (c) {
			case ORO -> {
				VentanaPropia.dorado(p, x, y, w, h, s, k);
				letra = VentanaPropia.TINTA;
				fondo = VentanaPropia.EN_ORO;
			}
			case VERDE -> {
				VentanaPropia.macizo(p, x, y, w, h, 0xFF7BE39A, 0xFF3FAE62, 0xFFC9FFD8, s, k);
				letra = 0xFF0C2A16;
				fondo = VentanaPropia.EN_VERDE;
			}
			case GRIS -> {
				VentanaPropia.macizo(p, x, y, w, h, 0xFF4A4E66, 0xFF383B50, 0xFF676C88, s * .4F, k);
				letra = 0xFFC9CCDC;
				fondo = VentanaPropia.EN_GRIS;
			}
			case ROJO -> VentanaPropia.macizo(p, x, y, w, h, 0xFFCB4B4C, 0xFF9A2F37, 0xFFFF9C98, s, k);
			case OTRO -> VentanaPropia.macizo(p, x, y, w, h, VentanaPropia.OTRO, VentanaPropia.OTRO2, VentanaPropia.FILO, s, k);
		}
		VentanaPropia.rotulo(p, h < BAJO ? "gruesa_10" : "gruesa_13", t, x, y, w, h, letra, fondo, k);
	}

	/** Los botones que no llegan a este alto llevan la letra pequeña. */
	private static final float BAJO = 34;

	/** El mismo letrero que se lleva en la calle sobre la cabeza, con la letra de Minecraft. */
	static void letrero(Pintor p, String titulo, int color, float medio, float y, float ancho) {
		Component yo = Component.literal(Minecraft.getInstance().getUser().getName()).withColor(0xFFFFFF);
		p.letrero(titulo == null ? yo : Component.empty().append(Matiz.escribir(titulo, color & 0xFFFFFF)).append(Component.literal(" · ").withColor(0xFFFFFF)).append(yo), medio, y, ancho, 0x78000000);
	}

	/** @return cuánto lleva y cuánto necesita, o null si no se cuenta */
	static float[] avance(Boton b) {
		return b.marcas.containsKey("van") ? new float[] {Float.parseFloat(b.marcas.get("van")), Math.max(1, Float.parseFloat(b.marcas.get("todos")))} : null;
	}

	static void barra(Pintor p, float x, float y, float w, float h, float va, int color) {
		p.caja(x, y, w, h, h / 2, 0x80060A1C);
		if (va > 0) {
			p.caja(x, y, Math.max(h, w * Math.min(1, va)), h, h / 2, color);
		}
	}

	static void chapa(Pintor p, String t, float x, float y, int letra, int fondo) {
		p.caja(x, y, p.mide("gruesa_10", t) + 16, 20, 10, fondo);
		p.texto("gruesa_10", t, x + 8, y + 13.5F, letra);
	}
}
