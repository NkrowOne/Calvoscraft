package gg.calvos.craft.cliente;

import gg.calvos.craft.CalvosCraft;
import gg.calvos.craft.Precio;
import gg.calvos.craft.cliente.VentanaPropia.Boton;
import java.util.List;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.core.ClientAsset;
import net.minecraft.resources.Identifier;
import net.minecraft.util.ARGB;
import net.minecraft.util.Mth;
import net.minecraft.util.Util;
import net.minecraft.world.entity.player.PlayerModelType;
import net.minecraft.world.entity.player.PlayerSkin;
import net.minecraft.world.phys.AABB;

/**
 * Ivy, la anfitriona de la plaza (juego/MenuIvy.java): a la izquierda, ella con lo que dice y la salud del jugador; a la derecha, la semana de regalos, el encargo del día y a dónde se puede ir.
 * Al recoger algo, en ese sitio se ven los premios uno a uno.
 */
final class IvyPropia extends MenuPropio {
	private static final float SALUD = 88, SEMANA = 158, ENCARGO = 82, ENTRE = 9, TITULO = 26;
	private static final int ROSA = 0xFFF08CC4, CELESTE = 0xFF7FD4FF;
	private static final int[] CONFETI = {0xFF5CFFC8, 0xFFFACC54, 0xFFC4A0DE, 0xFFFF82D6, 0xFF78DCFF};
	/** Lo que tarda en salir cada premio y lo que dura el confeti, en milisegundos. */
	private static final float SALE = 380, ENTRADA = 170, CAE = 2600;
	/** Desde cuándo se ven los premios: cada vez que el servidor contesta, la ventana es otra. */
	private static long desde;
	private static boolean ensenaba;

	private final Figura caja = new Figura(objeto("ivy/regalo"));
	private final boolean premia;
	private AvatarRenderState ivy;
	private List<Boton> dias, premios;
	private Boton encargo, recoger, cobrar, seguir, regalo, cura, ayuda, parcelas, salvaje, combates;

	IvyPropia(VentanaPropia ventana, Map<String, String> marcas) {
		super(ventana, marcas);
		this.premia = this.hay("recibo");
	}

	private void preparar() {
		if (this.seguir != null) {
			return;
		}
		List<Boton> l = this.piezas();
		this.dias = l.stream().filter(b -> b.marcas.containsKey("semana")).toList();
		this.premios = l.stream().filter(b -> b.marcas.containsKey("cuanto")).toList();
		this.encargo = l.stream().filter(b -> b.marcas.containsKey("paga")).findFirst().orElse(null);
		this.seguir = this.nuevo("Continuar", () -> this.tocar("continuar", 0));
		this.cura = this.nuevo("Cúrame", () -> this.tocar("cura", 0));
		this.ayuda = this.nuevo("Ayuda", () -> this.tocar("ayuda", 0));
		this.parcelas = this.nuevo("Mis parcelas", () -> this.tocar("parcelas", 0));
		this.salvaje = this.nuevo("Mundo salvaje", () -> this.tocar("salvaje", 0));
		this.combates = this.nuevo("Combates", () -> this.tocar("combates", 0));
		this.recoger = this.nuevo("Recoger el regalo", this::recoger);
		this.regalo = this.nuevo("El regalo de hoy", this::recoger);
		this.cobrar = this.nuevo("Recoger la recompensa", () -> this.tocar("encargo", 0));
		if (this.premia && !(this.sigue && ensenaba)) {
			desde = Util.getMillis();
		}
		ensenaba = this.premia;
	}

	private void recoger() {
		this.dias.stream().filter(b -> en(b, "hoy")).findFirst().ifPresent(b -> this.tocar(b.marcas.get("pieza"), 0));
	}

	/** El regalo también se recoge en su día; las demás tarjetas solo se leen. */
	@Override
	boolean alPulsar(Boton b) {
		if (en(b, "hoy")) {
			this.recoger();
		}
		return true;
	}

	@Override
	float[] dibujar(Pintor p, Boton salida) {
		this.preparar();
		int w = Math.min(p.ancho - 32, ANCHO), h = Math.min(p.alto - 24, ALTO), izq = Math.clamp(Math.round(w * .36F), 276, 324);
		float x = Math.round((p.ancho - w) / 2F), y = Math.round((p.alto - h) / 2F), arriba = y + CAB + M, alto = h - CAB - 2 * M, dx = x + izq + 2 * M, dw = w - izq - 3 * M;
		VentanaPropia.marco(p, x, y, w, h);
		VentanaPropia.cabecera(p, x, y, w, CAB, "feria_c", 420, 52);
		VentanaPropia.bajoCabecera(p, x, y + CAB, w);
		this.cabecera(p, "ivy", "Ivy", "La anfitriona de la plaza", x, y, w, salida);
		this.girar();
		this.escenario(p, x + M, arriba, izq, alto - SALUD - ENTRE);
		this.salud(p, x + M, arriba + alto - SALUD, izq, SALUD);
		if (this.premia) {
			this.recibo(p, dx, arriba, dw, alto);
		} else {
			this.semana(p, dx, arriba, dw, SEMANA);
			this.delDia(p, dx, arriba + SEMANA + ENTRE, dw, ENCARGO);
			this.sitios(p, dx, arriba + SEMANA + ENCARGO + 2 * ENTRE, dw, alto - SEMANA - ENCARGO - 2 * ENTRE);
		}
		return new float[] {x, y, w, h};
	}

	// ---- Ivy ----

	/** La de la plaza, con cada una de sus caras (herramientas/generar_ivy.py). */
	private static PlayerSkin cara(String cual) {
		return PlayerSkin.insecure(new ClientAsset.ResourceTexture(Identifier.fromNamespaceAndPath(CalvosCraft.ID, "entity/" + cual)), null, null, PlayerModelType.SLIM);
	}

	private static final PlayerSkin MIRA = cara("ivy"), ENTORNA = cara("ivy_medio"), CIERRA = cara("ivy_cerrados"), SONRIE = cara("ivy_feliz");

	/** Parpadea cada pocos segundos, y se alegra al ir a darte algo. */
	private static PlayerSkin gesto(boolean contenta) {
		long t = Util.getMillis() % 9300;
		long p = t > 4100 ? t - 4100 : t;
		return contenta ? SONRIE : p < 50 || p >= 150 && p < 200 ? ENTORNA : p < 150 ? CIERRA : MIRA;
	}

	private static AvatarRenderState ella() {
		LocalPlayer yo = Minecraft.getInstance().player;
		if (yo == null) {
			return null;
		}
		AvatarRenderState s = CapaEspalda.solo(yo);
		s.showHat = s.showJacket = s.showLeftSleeve = s.showRightSleeve = s.showLeftPants = s.showRightPants = true;
		return s;
	}

	private void escenario(Pintor p, float x, float y, float w, float h) {
		this.escena = new float[] {x, y, w, h};
		int luz = this.luz(ROSA);
		boolean hay = this.cuanto("regalo") > 0;
		float bloque = Math.min(h * .3F, w * .34F), medio = x + w * (hay ? .42F : .5F), pies = tarima(p, x, y, w, h, medio, bloque, luz);
		if (this.ivy == null) {
			this.ivy = ella();
		}
		if (this.ivy != null) {
			sombra(p, medio, pies, bloque);
			this.ivy.skin = gesto(this.marcas.containsKey("recibo") || this.encima(this.recoger) || this.encima(this.regalo) || this.encima(this.cobrar));
			this.personaje(p, this.ivy, medio - 1.2F * bloque, y, 2.4F * bloque, h, medio, pies, bloque, AurasPropias.CABECEO, this.vuelta(), true);
		}
		if (hay) {
			this.regalo(p, x, y, w, h, medio + 1.28F * bloque, pies + .02F * bloque, bloque);
		}
		this.bocadillo(p, this.marcas.get("habla"), x + 12, y + 8, w - 24, pies - 1.94F * bloque - 10 - y - 8, medio, pies - 1.9F * bloque);
		enmarcar(p, x, y, w, h, luz);
	}

	/** El de hoy, a su lado: se balancea y brilla hasta que se recoge. */
	private void regalo(Pintor p, float x, float y, float w, float h, float medio, float suelo, float bloque) {
		AABB m = this.caja.medidas;
		if (m == null) {
			return;
		}
		long t = Util.getMillis() % 3_600_000;
		float s = this.regalo.sobre, flota = 4 + 3 * Mth.sin(t / 420F) + 3 * s, lado = .78F * bloque / (float) Math.max(m.getXsize(), m.getYsize()) * (1 + .07F * s);
		int halo = Math.round(1.9F * bloque);
		p.imagenDe("escena/brillo", medio - halo / 2F, suelo - .4F * bloque - flota - halo / 2F, halo, halo, ARGB.color(Math.round(120 + 40 * Mth.sin(t / 420F) + 60 * s), 0xFFD98A));
		sombra(p, medio, suelo + 2, .8F * bloque);
		this.centrada(p, this.caja, x + 1, y + 1, w - 2, h - 2, medio, suelo - flota, lado, AurasPropias.CABECEO, 24 * Mth.sin(t / 900F));
		this.regalo.visible = true;
		this.ventana.colocar(this.regalo, medio - .5F * bloque, suelo - .95F * bloque - 6, bloque, bloque + 8);
	}

	/** La vida y el hambre del jugador, como en su barra, y lo que Ivy hace por ellas. */
	private void salud(Pintor p, float x, float y, float w, float h) {
		VentanaPropia.hueco(p, x, y, w, h);
		LocalPlayer yo = Minecraft.getInstance().player;
		if (yo == null) {
			return;
		}
		float lado = 13, paso = Math.min(12.5F, (w - 24 - 16) / 20F), cy = y + 13;
		int vida = Math.round(20 * yo.getHealth() / yo.getMaxHealth()), comida = yo.getFoodData().getFoodLevel();
		for (int k = 0; k < 10; k++) {
			float cx = x + 12 + k * paso, fx = x + w - 12 - lado - k * paso;
			p.imagenDeMinecraft(hud("heart/container"), cx, cy, (int) lado);
			if (vida > 2 * k) {
				p.imagenDeMinecraft(hud(vida > 2 * k + 1 ? "heart/full" : "heart/half"), cx, cy, (int) lado);
			}
			p.imagenDeMinecraft(hud("food_empty"), fx, cy, (int) lado);
			if (comida > 2 * k) {
				p.imagenDeMinecraft(hud(comida > 2 * k + 1 ? "food_full" : "food_half"), fx, cy, (int) lado);
			}
		}
		boolean sano = vida >= 20 && comida >= 20;
		int espera = this.cuanto("cura");
		float by = y + h - 48, ancho = w - 24 - 7 - 84;
		this.macizo(p, this.cura, espera > 0 || sano ? Color.GRIS : Color.OTRO, espera > 0 ? "En " + espera + " min" : sano ? "Salud completa" : "Cúrame", x + 12, by, ancho, 36);
		this.macizo(p, this.ayuda, Color.OTRO, "Ayuda", x + 12 + ancho + 7, by, 84, 36);
	}

	private static Identifier hud(String cual) {
		return Identifier.withDefaultNamespace("textures/gui/sprites/hud/" + cual + ".png");
	}

	// ---- La semana de regalos ----

	private void semana(Pintor p, float x, float y, float w, float h) {
		int dia = this.cuanto("dia");
		boolean hay = this.cuanto("regalo") > 0;
		String racha = dia == 1 ? hay ? "Empieza tu racha" : "Racha: primer día" : "Racha: " + (hay ? dia - 1 : dia) + (dia == 2 && hay ? " día" : " días seguidos");
		float an = p.mide("fina_12", racha), cy = y + TITULO, alto = h - TITULO - 42;
		VentanaPropia.seccion(p, "Regalo diario", x, y + 13, w - an - 10);
		p.texto("fina_12", racha, x + w - an, y + 13, VentanaPropia.SUAVE);
		float cada = (w - 6 * 6) / 7;
		Boton lee = this.senalada(this.dias), hoy = this.dias.stream().filter(b -> en(b, "hoy")).findFirst().orElse(null);
		for (int i = 0; i < this.dias.size(); i++) {
			if (this.dias.get(i) != hoy) {
				this.dia(p, this.dias.get(i), x + i * (cada + 6), cy, cada, alto, i == 6, 0);
			}
		}
		if (hoy != null) { // Sale por delante de los demás.
			this.dia(p, hoy, x + this.dias.indexOf(hoy) * (cada + 6), cy, cada, alto, this.dias.indexOf(hoy) == 6, 1);
		}
		// Debajo, lo que trae el que se señala; si no, el de hoy o el siguiente.
		float by = y + h - 34, boton = hay ? 172 : 0;
		Boton lleva = lee != null ? lee : hoy != null ? hoy : this.dias.stream().filter(b -> en(b, "luego")).findFirst().orElse(this.dias.getLast());
		String cuando = lleva == hoy ? "Hoy" : en(lleva, "hecho") ? nombre(lleva) + ", recogido" : lee == null ? "Mañana" : nombre(lleva);
		VentanaPropia.hueco(p, x, by, w - boton - (hay ? 8 : 0), 34);
		p.texto("gruesa_10", cuando, x + 12, by + 21, lleva == hoy ? VentanaPropia.ORO : VentanaPropia.ACOMPANA);
		float tx = x + 20 + p.mide("gruesa_10", cuando), dicho = w - boton - (hay ? 8 : 0) - 12 - (tx - x);
		String trae = (lleva.ayuda == null ? "" : lleva.ayuda) + (lleva.marcas.containsKey("doble") ? " · regalo doble" : "");
		Parrafo.enLinea(p, "fina_12", trae, tx, by + 21.5F, dicho, VentanaPropia.BLANCO, this.ventana.lleva());
		if (hay) {
			this.macizo(p, this.recoger, Color.ORO, "Recoger el regalo", x + w - boton, by - 1, boton, 37);
		}
	}

	private void dia(Pintor p, Boton b, float x, float y, float w, float h, boolean gordo, float luce) {
		b.visible = true;
		this.ventana.colocar(b, x, y, w, h);
		boolean hecho = en(b, "hecho");
		float late = .5F + .5F * Mth.sin(Util.getMillis() / 420F), e = luce, s = b.sobre;
		x -= 3 * e;
		y -= 3 * e;
		w += 6 * e;
		h += 6 * e;
		int color = gordo ? CELESTE : ROSA;
		carta(p, x, y, w, h, 9, color, ARGB.srgbLerp(.5F * s, VentanaPropia.CARTA2, 0xFFFFFFFF & ARGB.srgbLerp(.2F, VentanaPropia.CARTA2, 0xFFFFFFFF)), VentanaPropia.CARTA, ARGB.srgbLerp(s, VentanaPropia.LINEA, 0xFFFFFFFF), e);
		p.recortar(x + 1, y + 1, w - 2, h - 2);
		if (!hecho) {
			int halo = Math.round(w * (gordo || e > 0 ? 1.7F : 1.2F));
			p.imagenDe("escena/brillo", x + w / 2 - halo / 2F, y + h * .48F - halo / 2F, halo, halo, ARGB.color(Math.round(e > 0 ? 150 + 60 * late : gordo ? 110 : 40), e > 0 ? 0xFFF0B8 : color));
		}
		p.sinRecortar();
		p.centrado(e > 0 ? "gruesa_10" : "fina_10", e > 0 ? "Hoy" : nombre(b), x + w / 2, y + 14, w - 6, e > 0 ? 0xFFFFFFFF : hecho ? VentanaPropia.APAGADO : gordo ? CELESTE : VentanaPropia.SUAVE);
		int lado = Math.round(Math.min(w * .62F, h - 42));
		float cx = x + w / 2, cy = y + 18 + lado / 2F;
		p.objeto(this.objeto(b), cx, cy, lado, hecho ? APAGADO : 0xFFFFFFFF);
		int uds = Integer.parseInt(b.marcas.get("uds"));
		if (uds > 1 && !hecho) {
			p.contorno("gruesa_10", String.valueOf(uds), cx + lado * .42F, cy + lado * .5F, 1.2F, 0xFFFFFFFF);
		}
		if (hecho) {
			hecho(p, x + w / 2, y + h - 13, 15);
		} else {
			String gana = Precio.MONEDA + b.marcas.get("gana");
			p.centrado("gruesa_10", gana, x + w / 2, y + h - 8, w - 6, e > 0 ? 0xFFFFF3D6 : VentanaPropia.ORO);
		}
	}

	// ---- El encargo del día ----

	private void delDia(Pintor p, float x, float y, float w, float h) {
		Map<String, String> m = this.encargo.marcas;
		boolean listo = en(this.encargo, "listo"), hecho = en(this.encargo, "hecho");
		VentanaPropia.seccion(p, "Encargo del día", x, y + 13, w);
		float cy = y + 22, alto = h - 22, lado = alto - 14;
		VentanaPropia.hueco(p, x, cy, w, alto);
		hueco(p, x + 7, cy + 7, lado, listo ? 1 : 0, true);
		p.objeto(this.objeto(this.encargo), x + 7 + lado / 2, cy + 7 + lado / 2, Math.round(lado * .78F), hecho ? APAGADO : 0xFFFFFFFF);
		float der = listo ? 158 : 104, tx = x + lado + 19, tw = w - lado - 19 - der - 16;
		Parrafo.enLinea(p, "gruesa_13", nombre(this.encargo), tx, cy + 24, tw, VentanaPropia.BLANCO, this.ventana.lleva());
		if (hecho) {
			p.desde("fina_12", "Completado. Mañana habrá otro.", tx, cy + 43, tw, VentanaPropia.VERDE);
		} else {
			avance(p, m, tx, cy + 44, tw);
		}
		float rx = x + w - der - 7;
		if (listo) {
			this.macizo(p, this.cobrar, Color.ORO, Precio.boton("Recoger", Precio.MONEDA + m.get("paga")), rx, cy + (alto - 38) / 2, der, 39);
		} else {
			paga(p, hecho ? "Has recibido" : "Recompensa", Integer.parseInt(m.get("paga")), rx, cy + 7, der, lado);
		}
	}

	// ---- A dónde se puede ir ----

	private void sitios(Pintor p, float x, float y, float w, float h) {
		float cada = (w - 2 * 8) / 3;
		int cuesta = this.cuanto("cuesta");
		boolean todas = !this.hay("cuesta");
		this.sitio(p, this.parcelas, "barrio_c", "parcela", 0xFF3F8A55, this.marcas.get("parcela"), todas ? null : cuesta == 0 ? "Gratis" : Precio.MONEDA + gg.calvos.craft.juego.Texto.numero(cuesta), x, y, cada, h);
		this.sitio(p, this.salvaje, "cumbres_c", "salvaje", 0xFF3B76B8, "Un lugar al azar", "Hay PvP", x + cada + 8, y, cada, h);
		this.sitio(p, this.combates, "noche_c", "clasificacion", 0xFF8C3F4C, "Clasificación de jugadores", null, x + 2 * (cada + 8), y, cada, h);
	}

	/** Una tarjeta con el paisaje de donde lleva. @param nota lo de abajo a la derecha, o null */
	private void sitio(Pintor p, Boton b, String paisaje, String figura, int color, String que, String nota, float x, float y, float w, float h) {
		b.visible = true;
		this.ventana.colocar(b, x, y, w, h);
		float s = b.sobre, baja = 1.5F * b.hundido;
		y += baja;
		p.caja(x, y + 2, w, h, 10, 0x70000000);
		p.caja(x, y, w, h, 10, ARGB.srgbLerp(.10F + .16F * s, color, 0xFFFFFFFF), ARGB.srgbLerp(.52F - .2F * s, color, 0xFF0A1026), false);
		p.recortar(x + 1, y + 1, w - 2, h - 2);
		int ch = Math.round(Math.min(h * .62F, 62)), cw = Math.round(ch * 1260 / 156F);
		p.imagenDe("escena/" + paisaje, x + w - cw * .74F, y + h - 30 - ch + 4, cw, ch, ARGB.color(Math.round(170 + 60 * s), 0xFFFFFF));
		int fondo = ARGB.srgbLerp(.66F, color, 0xFF0A1026);
		p.caja(x, y + h - 42, w, 42, 0, fondo);
		p.sinRecortar();
		int lado = Math.round(Math.min(h - 46, 56) * (1 + .05F * s));
		p.figura(figura, x + 8, y + h - 44 - lado + 4, lado);
		p.desde("gruesa_13", nombre(b), x + 11, y + h - 25, w - 20, VentanaPropia.BLANCO);
		float an = nota == null ? 0 : p.mide("gruesa_10", nota) + 6;
		Parrafo.enLinea(p, "fina_10", que, x + 11, y + h - 10, w - 22 - an, 0xD8FFFFFF, this.ventana.lleva());
		if (nota != null) {
			p.texto("gruesa_10", nota, x + w - 10 - an + 6, y + h - 10, nota.equals("Gratis") ? VentanaPropia.VERDE : nota.charAt(0) == Precio.MONEDA ? VentanaPropia.ORO : 0xFFFF9C98);
		}
		p.borde(x, y, w, h, 10, 1, ARGB.srgbLerp(s, ARGB.color(70, 0xFFFFFF), 0xFFFFFFFF));
	}

	// ---- Lo que se acaba de recoger ----

	private void recibo(Pintor p, float x, float y, float w, float h) {
		float t = Util.getMillis() - desde;
		boolean extra = this.cuanto("extra") > 0;
		float pie = 44, alto = h - pie - ENTRE, medio = x + w / 2;
		int luz = extra ? VentanaPropia.ORO : ROSA;
		fondo(p, "feria", .5F, x, y, w, alto, medio, y + alto * .80F, y + alto * .80F, alto * .42F, luz);
		p.centrado("gruesa_18", this.marcas.get("recibo"), medio, y + 34, w - 40, extra ? VentanaPropia.ORO : VentanaPropia.BLANCO);
		int n = this.premios.size();
		float cada = Math.min(124, (w - 40 - 10 * (n - 1)) / n), total = n * cada + 10 * (n - 1), cy = y + 54, ca = alto - 54 - 44;
		for (int i = 0; i < n; i++) {
			float va = Mth.clamp((t - 120 - i * ENTRADA) / SALE, 0, 1);
			if (va > 0) {
				this.premio(p, this.premios.get(i), medio - total / 2 + i * (cada + 10), cy, cada, ca, va);
			}
		}
		p.centrado("fina_12", this.marcas.get("pie"), medio, y + alto - 17, w - 40, VentanaPropia.ACOMPANA);
		confeti(p, x + 2, y + 2, w - 4, alto - 4, t);
		enmarcar(p, x, y, w, alto, luz);
		this.macizo(p, this.seguir, Color.ORO, "Continuar", x, y + h - pie, w, pie);
	}

	/** @param va cuánto ha salido, de 0 a 1 */
	private void premio(Pintor p, Boton b, float x, float y, float w, float h, float va) {
		float u = va - 1, e = 1 + 2.3F * u * u * u + 1.3F * u * u; // Se pasa un poco y vuelve.
		float cx = x + w / 2, cy = y + h / 2, ancho = w * e, alto = h * e;
		p.caja(cx - ancho / 2, cy - alto / 2, ancho, alto, 11, 0x78101634, 0xA0090D22, false);
		p.borde(cx - ancho / 2, cy - alto / 2, ancho, alto, 11, 1, 0x50FFFFFF);
		int halo = Math.round(Math.min(w, h) * 1.5F * e), lado = Math.round(Math.min(w * .66F, h - 62) * e);
		p.imagenDe("escena/brillo", cx - halo / 2F, y + 8 + lado / 2F - halo / 2F, halo, halo, ARGB.color(Math.round(150 * va), 0xFFE2A0));
		p.objeto(this.objeto(b), cx, cy - 22 * e, lado);
		if (va > .6F) {
			p.centrado("gruesa_21", "+" + b.marcas.get("cuanto"), cx, y + h - 28, w - 10, VentanaPropia.ORO);
			p.centrado("fina_12", nombre(b), cx, y + h - 11, w - 8, VentanaPropia.BLANCO);
		}
	}

	private static void confeti(Pintor p, float x, float y, float w, float h, float t) {
		if (t > CAE) {
			return;
		}
		for (int i = 0; i < 70; i++) {
			float a = frac(i * .6180F), b = frac(i * .3819F + .17F), c = frac(i * .7548F + .41F), va = t / CAE;
			float px = x + w * (a + .05F * Mth.sin(t / 240F + i)), py = y - 12 + (h + 24) * (va * (1.1F + .9F * b) - .25F * c), lado = 4 + 3 * c;
			if (py > y && py < y + h - lado) {
				float plano = Math.abs(Mth.cos(t / (130F + 90 * b) + i));
				p.caja(px, py + lado * (1 - plano) / 2, lado, Math.max(1, lado * plano), 1, ARGB.color(Math.round(235 * Math.min(1, 4 * (1 - va))), CONFETI[i % CONFETI.length]));
			}
		}
	}

	private static float frac(float v) {
		return v - Mth.floor(v);
	}
}
