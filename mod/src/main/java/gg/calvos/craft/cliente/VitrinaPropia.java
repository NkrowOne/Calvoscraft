package gg.calvos.craft.cliente;

import com.mojang.math.Transformation;
import gg.calvos.craft.CalvosCraft;
import gg.calvos.craft.Matiz;
import gg.calvos.craft.cliente.VentanaPropia.Boton;
import java.util.List;
import java.util.Map;
import net.minecraft.client.Minecraft;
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

	VitrinaPropia(VentanaPropia ventana, Map<String, String> marcas) {
		this.ventana = ventana;
		this.marcas = marcas;
	}

	/** @return la que toca, o null si la ventana no es de estas */
	static VitrinaPropia de(VentanaPropia v, Map<String, String> marcas) {
		return marcas.containsKey("auras") ? new AurasPropias(v, marcas) : marcas.containsKey("coleccion") ? new MiColeccionPropia(v, marcas) : ColeccionPropia.cual(marcas) != null ? new ColeccionPropia(v, marcas) : null;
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
		return b.marcas.get("estado").equals(estado);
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

	void soltar() {
		this.cogido = false;
	}

	/** @return si la rueda ha movido algo suyo */
	boolean rueda(float cuanto) {
		return false;
	}

	// ---- El dibujo ----

	/** Al abrir, la que se pide, la que se lleva o la primera. @return la que se ve: la que se señala o, si no, la elegida */
	final Boton mira(List<Boton> l, String pedida) {
		if (this.elegida == null) {
			this.elegida = l.stream().filter(b -> b.marcas.get("pieza").equals(pedida)).findFirst().or(() -> l.stream().filter(b -> en(b, "EN_USO")).findFirst()).orElse(l.getFirst());
		}
		return l.stream().filter(b -> b.visible && b.isMouseOver(this.ventana.ratonX * this.ventana.medida(), this.ventana.ratonY * this.ventana.medida())).findFirst().orElse(this.elegida);
	}

	final void cabecera(Pintor p, String figura, String titulo, float x, float y, float w, List<Boton> l, Boton salida) {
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
		p.figura(figura, izq, y + 3, 48);
		p.texto("gruesa_18", titulo, izq + 60, y + 26, 0xFFFFFFFF);
		String dice = this.marcas.get("dice");
		// Una de serie no se ha conseguido: no cuenta.
		List<Boton> cuentan = l.stream().filter(b -> !b.marcas.containsKey("serie")).toList();
		String van = this.marcas.containsKey("van") ? "Has reunido " + this.marcas.get("van") + " de " + this.marcas.get("todos") : "Tienes " + cuentan.stream().filter(b -> !en(b, "FALTA")).count() + " de " + cuentan.size();
		p.texto("fina_12", dice != null ? dice : van, izq + 60, y + 43, dice != null ? VentanaPropia.ORO : VentanaPropia.ACOMPANA);
		int monedas = Integer.parseInt(this.marcas.getOrDefault("monedas", "0"));
		float ancho = Monedas.todo(monedas, 22);
		p.caja(der - ancho - 20, y + 10, ancho + 20, 34, 9, 0x70081024);
		Monedas.pintar(p, monedas, der - 10, y + 38, 22, 0);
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
		float medio = x + w / 2, tw = TARIMA * bloque, th = tw * 146 / 512, pies = y + h - th * .72F - 26, suelo = pies - .28F * bloque;
		p.caja(x - 1, y - 1, w + 2, h + 2, 13, VentanaPropia.FILO);
		p.caja(x, y, w, h, 12, ARGB.srgbLerp(.16F, 0xFF0E1230, luz), ARGB.srgbLerp(.34F, 0xFF141838, luz), false);
		p.recortar(x + 1, y + 1, w - 2, h - 2);
		int cw = Math.round(Math.max(w * 2.1F, 780)), ch = Math.round(cw * 72 / 780F);
		p.alfa = .5F;
		p.imagenDe("escena/ciudad", medio - cw * .716F, suelo - ch + 1, cw, ch, ARGB.srgbLerp(.35F, 0xFFFFFFFF, luz));
		p.alfa = 1;
		p.caja(x, suelo, w, y + h - suelo - 12, 0, ARGB.srgbLerp(.20F, 0xFF12152E, luz), 0xFF0B0E20, false);
		p.caja(x, y + h - 24, w, 24, 12, 0xFF0B0E20);
		p.caja(x, suelo, w, 1, 0, ARGB.color(70, luz));
		// La luz de detrás y la que cae desde arriba.
		float pulso = .5F + .5F * Mth.sin(Util.getMillis() / 900F);
		int halo = Math.round(3.3F * bloque), foco = Math.round(1.9F * bloque), largo = Math.round(4.4F * bloque);
		p.imagenDe("escena/brillo", medio - halo / 2F, pies - 1.05F * bloque - halo / 2F, halo, halo, ARGB.color(Math.round(110 + 26 * pulso), luz));
		p.imagenDe("escena/brillo", medio - foco / 2F, pies - 2.1F * bloque - largo / 2F, foco, largo, ARGB.color(56, 0xFFFFFFFF));
		// La tarima, con su reflejo en el suelo.
		p.imagenDe("escena/brillo", medio - tw * .78F, pies - th * .1F, Math.round(tw * 1.56F), Math.round(th * 1.5F), ARGB.color(96, luz));
		p.imagenDe("escena/tarima", medio - tw / 2, pies - th * .28F, Math.round(tw), Math.round(th), ARGB.srgbLerp(.28F, 0xFFD8DCF0, luz));
		p.imagenDe("escena/tarima_luz", medio - tw / 2, pies - th * .28F, Math.round(tw), Math.round(th), ARGB.srgbLerp(.25F + .2F * pulso, luz, 0xFFFFFFFF));
		p.imagenDe("escena/brillo", medio - tw * .42F, pies - th * .36F, Math.round(tw * .84F), Math.round(th * .72F), ARGB.color(Math.round(70 + 40 * pulso), luz));
		return pies;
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

	private static final Display.RenderState QUIETA = new Display.RenderState(
		Display.GenericInterpolator.constant(Transformation.IDENTITY), Display.BillboardConstraints.FIXED, LightCoordsUtil.FULL_BRIGHT, Display.FloatInterpolator.constant(0), Display.FloatInterpolator.constant(0), -1
	);
	/** La pieza que se ve en 3D, ya preparada, y lo que ocupa. */
	private ItemDisplayEntityRenderState figura;
	private String modelo;
	private AABB medidas;

	/** Lo que ocupa esa pieza, en bloques, o null si no tiene modelo. */
	final AABB medidas(String cual) {
		if (!cual.equals(this.modelo)) {
			this.modelo = cual;
			this.figura = new ItemDisplayEntityRenderState();
			this.figura.entityType = EntityTypes.ITEM_DISPLAY;
			this.figura.lightCoords = LightCoordsUtil.FULL_BRIGHT;
			Minecraft.getInstance().getItemModelResolver().updateForTopItem(this.figura.item, objeto(cual), ItemDisplayContext.NONE, Minecraft.getInstance().level, null, 0);
			this.medidas = this.figura.item.isEmpty() ? null : this.figura.item.getModelBoundingBox();
			this.figura.renderState = QUIETA;
			Directas.aparte(this.figura);
		}
		return this.medidas;
	}

	/** La pieza de {@link #medidas}, apoyada en ese suelo. @param bloque lo que mide un bloque */
	final void pieza(Pintor p, float x, float y, float w, float h, float medio, float suelo, float bloque, float cabeceo) {
		if (this.medidas == null) {
			return;
		}
		this.figura.entityYRot = 180 - this.vuelta();
		float u = p.unidad(), alto = suelo + (float) this.medidas.minY * bloque * Mth.cos(cabeceo * Mth.DEG_TO_RAD);
		int x0 = Math.round(x * u), y0 = Math.round(y * u), x1 = Math.round((x + w) * u), y1 = Math.round((y + h) * u);
		this.ventana.lienzo.pose().pushMatrix();
		this.ventana.lienzo.pose().identity();
		this.ventana.lienzo.entity(this.figura, bloque * u, new Vector3f(0, (alto * u - (y0 + y1) / 2F) / (bloque * u), 0), new Quaternionf().rotateZ(Mth.PI).rotateX(-cabeceo * Mth.DEG_TO_RAD), null, x0, y0, x1, y1);
		this.ventana.lienzo.pose().popMatrix();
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
		hacer.visible = true;
		this.ventana.colocar(hacer, x, y, w, h);
		// Mientras se señala otra, lo que se podría hacer con ella: al llegar el ratón al botón, vuelve a ser el de la elegida.
		Map<String, String> m = mira.marcas;
		boolean falta = m.containsKey("falta") || m.containsKey("informa"), quita = en(mira, "EN_USO");
		String t = m.get("texto");
		int letra = VentanaPropia.TINTA;
		if (this.seguro && mira == this.elegida) {
			VentanaPropia.macizo(p, x, y, w, h, 0xFF7BE39A, 0xFF3FAE62, 0xFFC9FFD8, hacer.sobre, hacer.hundido);
			t = "Confirma con otro clic" + (m.get("confirma").isEmpty() ? "" : ": " + m.get("confirma"));
			letra = 0xFF0C2A16;
		} else if (falta) {
			VentanaPropia.macizo(p, x, y, w, h, 0xFF4A4E66, 0xFF383B50, 0xFF676C88, hacer.sobre * .4F, hacer.hundido);
			letra = 0xFFC9CCDC;
		} else if (quita) {
			VentanaPropia.macizo(p, x, y, w, h, VentanaPropia.OTRO, VentanaPropia.OTRO2, VentanaPropia.FILO, hacer.sobre, hacer.hundido);
			letra = 0xFFFFFFFF;
		} else {
			VentanaPropia.dorado(p, x, y, w, h, hacer.sobre, hacer.hundido);
		}
		p.centrado("gruesa_13", t, x + w / 2, y + 23.5F + 2 * hacer.hundido, w - 20, letra);
	}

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
