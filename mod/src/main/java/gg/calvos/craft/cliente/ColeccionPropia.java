package gg.calvos.craft.cliente;

import gg.calvos.craft.cliente.VentanaPropia.Boton;
import gg.calvos.craft.juego.Espalda;
import gg.calvos.craft.red.EspaldaPayload.Puesta;
import gg.calvos.craft.red.VestidorPayload;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.server.dialog.ActionButton;
import net.minecraft.server.dialog.CommonButtonData;
import net.minecraft.util.ARGB;
import net.minecraft.util.Mth;
import net.minecraft.util.Util;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.AABB;

/**
 * Los títulos, los gorros, las entradas, las estatuas y los objetos. A la izquierda, la pieza que se mira como es en el juego: sobre el propio jugador, si se lleva puesta, o en 3D en la tarima, y qué se puede hacer con ella;
 * a la derecha, todas. Los títulos van en tarjetas con su nombre; lo demás, en casillas con su dibujo ({@link DibujoDePieza}). Lo que tiene y lo que puede hacer lo dice juego/VentanaColeccion.java.
 */
final class ColeccionPropia extends VitrinaPropia {
	/** Cuánto ocupa lo de la izquierda, entre esos dos anchos, y cuántas casillas caben en un renglón; con 0, tarjetas. */
	private enum Apartado {
		TITULOS("Títulos", .375F, 290, 336, 0), GORROS("Gorros", .40F, 300, 352, 7), ENTRADAS("Entradas", .50F, 360, 440, 4), ESTATUAS("Estatuas", .42F, 310, 370, 6), OBJETOS("Objetos", .40F, 300, 352, 7);

		final String clave = this.name().toLowerCase(Locale.ROOT), nombre;
		final float izquierda;
		final int poco, mucho, columnas;

		Apartado(String nombre, float izquierda, int poco, int mucho, int columnas) {
			this.nombre = nombre;
			this.izquierda = izquierda;
			this.poco = poco;
			this.mucho = mucho;
			this.columnas = columnas;
		}
	}

	/** Lo que mide la ficha, con su dibujo o sin él, el renglón del chat, el nombre de un grupo y lo que hay entre dos grupos, entre dos tarjetas y entre dos grupos que van en el mismo renglón. */
	private static final float FICHA = 150, CORTA = 130, CHAT = 34, NOMBRE = 23, ENTRE = 11, HUECO = 6, SEPARA = 20;
	/** El alto de una tarjeta y el de una casilla: el que quepa, entre el primero y el último; si no caben, el de en medio, y la lista se desplaza. */
	private static final float[] TARJETA = {32, 38, 50}, CASILLA = {40, 56, 112};
	/** Lo que mide de ancho una tarjeta como poco: con la ventana pequeña van de dos en dos. Y el alto desde el que cabe el nombre bajo el dibujo. */
	private static final float ESTRECHA = 148, CON_NOMBRE = 76;
	/** Los bloques que se ven del cuerpo y a qué altura empiezan: con el título encima, y con un gorro, que necesita sitio. */
	private static final float BUSTO = 1.02F, CINTURA = .90F, CON_GORRO = 1.4F, PECHO = 1.02F;
	private static final String GIRA = "Arrastra para girar";
	private static final int PASTILLA = 0xFF10183A, SIN_TINTE = 0xFFFFFF;
	/** Cuánto ha bajado la lista, cuando no cabe entera, y de qué apartado. Se conserva al ponerse algo, que abre la ventana otra vez. */
	private static float bajado;
	private static Apartado de;

	private final Apartado cual;
	private int tono, antes;
	private long desde;
	private float sobra;
	private boolean abierta;
	/** Para oír el instrumento elegido. */
	private Boton escuchar;
	private final Map<Boton, ItemStack> objetos = new IdentityHashMap<>();

	ColeccionPropia(VentanaPropia ventana, Map<String, String> marcas) {
		super(ventana, marcas);
		this.cual = cual(marcas);
		if (de != this.cual) {
			de = this.cual;
			bajado = 0;
		}
	}

	static Apartado cual(Map<String, String> marcas) {
		return Arrays.stream(Apartado.values()).filter(a -> marcas.containsKey(a.clave)).findFirst().orElse(null);
	}

	@Override
	boolean pulsar(Boton b) {
		if (b != this.escuchar) {
			return super.pulsar(b);
		}
		this.ventana.runAction(Optional.of(new ClickEvent.RunCommand("/perfil objetos " + this.elegida.marcas.get("pieza") + " escuchar")));
		return true;
	}

	@Override
	float[] pintar(Pintor p, Boton salida) {
		if (this.escuchar == null) {
			this.escuchar = this.ventana.boton(new ActionButton(new CommonButtonData(Component.literal("Escuchar"), 100), Optional.empty()));
			List<Boton> todos = new ArrayList<>(this.ventana.botones());
			todos.add(this.escuchar);
			this.ventana.cambiar(todos);
		}
		this.escuchar.visible = false;
		List<Boton> l = this.piezas();
		Boton mira = this.mira(l, this.marcas.get(this.cual.clave));
		int w = Math.min(p.ancho - 32, ANCHO), h = Math.min(p.alto - 24, ALTO), izq = Math.clamp(Math.round(w * this.cual.izquierda), this.cual.poco, this.cual.mucho);
		float x = Math.round((p.ancho - w) / 2F), y = Math.round((p.alto - h) / 2F), arriba = y + CAB + M, alto = h - CAB - 2 * M, dx = x + izq + 2 * M, dw = w - izq - 3 * M;
		VentanaPropia.tintar(Tinte.MORADO);
		VentanaPropia.marco(p, x, y, w, h);
		VentanaPropia.cabecera(p, x, y, w, CAB, "ciudad_c", 420, 52);
		VentanaPropia.bajoCabecera(p, x, y + CAB, w);
		this.cabecera(p, this.cual.clave, this.cual.nombre, x, y, w, l, salida);
		int columnas = this.cual.columnas > 0 ? this.cual.columnas : Math.clamp((int) ((dw + AIRE) / (ESTRECHA + AIRE)), 1, 3);
		List<Fila> filas = this.filas(l, columnas);
		if (this.cual.columnas > 0 && this.cabe(filas, alto - CORTA - 10) >= CON_NOMBRE) {
			// Son pocas: la ficha cabe debajo de ellas, y la escena se queda con toda la altura.
			this.escena(p, x + M, arriba, izq, alto, mira);
			this.lista(p, dx, arriba, dw, alto - CORTA - 10, l, filas, columnas);
			this.ficha(p, dx, arriba + alto - CORTA, dw, CORTA, false, mira);
		} else {
			this.escena(p, x + M, arriba, izq, alto - FICHA - 10, mira);
			this.ficha(p, x + M, arriba + alto - FICHA, izq, FICHA, true, mira);
			this.lista(p, dx, arriba, dw, alto, l, filas, columnas);
		}
		return new float[] {x, y, w, h};
	}

	private static boolean deRango(Boton b) {
		return b.marcas.get("pieza").equals(VestidorPayload.RANGO.replace('/', '.'));
	}

	private static boolean titulo(Boton b) {
		return b.marcas.get("pieza").startsWith("titulo.");
	}

	// ---- Cómo es ----

	private void escena(Pintor p, float x, float y, float w, float h, Boton mira) {
		long ahora = Util.getMillis();
		int color = color(mira);
		if (color != this.tono) {
			this.antes = this.tono == 0 ? color : this.tono;
			this.tono = color;
			this.desde = ahora;
		}
		int luz = ARGB.srgbLerp(Mth.clamp((ahora - this.desde) / CAMBIA, 0, 1), this.antes, this.tono);
		this.escena = new float[] {x, y, w, titulo(mira) ? h - CHAT : h};
		this.girar();
		if (mira.marcas.containsKey("modelo") || mira.marcas.containsKey("espalda")) {
			this.enTarima(p, x, y, w, h, luz, mira);
		} else {
			this.busto(p, x, y, w, h, luz, mira);
		}
	}

	/** El jugador, de cintura para arriba, con el título sobre la cabeza y como se lee en el chat, o con el gorro puesto. */
	private void busto(Pintor p, float x, float y, float w, float h, int luz, Boton mira) {
		String gorro = mira.marcas.get("gorro");
		float alto = gorro == null ? h - CHAT : h, rotulo = gorro == null ? 44 : 0, bloque = Math.min((alto - rotulo - 8) / (gorro == null ? BUSTO : CON_GORRO), w / 1.5F);
		float medio = x + w / 2, pies = y + alto + (gorro == null ? CINTURA : PECHO) * bloque, pulso = .5F + .5F * Mth.sin(Util.getMillis() / 900F);
		p.caja(x - 1, y - 1, w + 2, h + 2, 13, VentanaPropia.FILO);
		p.caja(x, y, w, h, 12, ARGB.srgbLerp(.20F, 0xFF0E1230, luz), ARGB.srgbLerp(.42F, 0xFF161A3C, luz), false);
		p.recortar(x + 1, y + 1, w - 2, h - 2);
		int cw = Math.round(w * 3), ch = Math.round(cw * 72 / 780F), halo = Math.round(2.5F * bloque);
		p.alfa = .42F;
		p.imagenDe("escena/ciudad", medio - cw * .716F, y + alto - ch + 2, cw, ch, ARGB.srgbLerp(.35F, 0xFFFFFFFF, luz));
		p.alfa = 1;
		p.imagenDe("escena/brillo", medio - halo / 2F, pies - 1.5F * bloque - halo / 2F, halo, halo, ARGB.color(Math.round(104 + 26 * pulso), luz));
		this.personaje(p, gorro, x, y, w, alto, medio, pies, bloque, 0);
		// La luz de detrás le llega también al pecho: así no parece recortado.
		p.caja(x, y + alto - 46, w, 46, 0, ARGB.color(0, 0xFF0B0E20), 0x900B0E20, false);
		if (gorro == null) {
			letrero(p, nombre(mira), color(mira), medio, y + 26, w - 24);
			this.enElChat(p, x, y + alto, w, mira);
		} else if (Math.abs(giro) < 1) {
			// A un lado: en el medio taparía la ropa.
			p.texto("fina_10", GIRA, x + w - 10 - p.mide("fina_10", GIRA), y + h - 9, 0x90FFFFFF);
		}
		enmarcar(p, x, y, w, h, luz);
	}

	/** Lo que no se lleva en la cabeza: la pieza sola, el jugador sobre su pedestal o con ella a la espalda. */
	private void enTarima(Pintor p, float x, float y, float w, float h, int luz, Boton mira) {
		LocalPlayer yo = Minecraft.getInstance().player;
		String modelo = mira.marcas.get("modelo"), gorro = mira.marcas.get("gorro"), espalda = mira.marcas.get("espalda");
		boolean entrada = this.cual == Apartado.ENTRADAS;
		float cabeceo = AurasPropias.CABECEO, medio = x + w / 2, ancha = entrada ? w * .92F / TARIMA : Math.min(h / 2.9F, w / 2.8F), pies = tarima(p, x, y, w, h, ancha, luz), cabe = pies - y - 16;
		if (espalda != null && yo != null) {
			float bloque = cabe / 2.15F;
			sombra(p, medio, pies, bloque);
			// Lo del hombro asoma por delante; lo demás se ve por detrás.
			Espalda.Colgado c = Espalda.COLGADOS.get(espalda);
			this.personaje(p, CapaEspalda.probar(yo, new Puesta(yo.getUUID(), espalda, SIN_TINTE, 0)), x, y, w, h, medio, pies, bloque, cabeceo, this.vuelta() + (c != null && c.y() < 0 ? 0 : 150), true);
		} else if (modelo != null) {
			AABB m = this.medidas(modelo);
			if (m != null) {
				float largo = (float) Math.hypot(m.getXsize(), m.getZsize()), alto = (float) m.getYsize() * Mth.cos(cabeceo * Mth.DEG_TO_RAD) + largo * .5F * Mth.sin(cabeceo * Mth.DEG_TO_RAD);
				float encima = gorro == null ? 0 : 2.35F, bloque = Math.min(cabe / (alto + encima), TARIMA * ancha * (entrada ? .98F : .74F) / largo);
				if (!entrada) { // Debajo de una entrada se pasa: no hay nada que dé sombra.
					sombra(p, medio, pies, largo * bloque * .95F);
				}
				if (this.cual == Apartado.OBJETOS) {
					this.centrada(p, x, y, w, h, medio, pies, bloque, cabeceo);
				} else {
					this.pieza(p, x, y, w, h, medio, pies, bloque, cabeceo);
				}
				if (gorro != null && yo != null) {
					AvatarRenderState s = con(yo, gorro);
					this.personaje(p, s, x, y, w, h, medio, pies - (float) m.getYsize() * bloque * Mth.cos(cabeceo * Mth.DEG_TO_RAD), bloque, cabeceo, this.vuelta(), false);
				}
			}
		}
		if (Math.abs(giro) < 1) {
			p.texto("fina_12", GIRA, medio - p.mide("fina_12", GIRA) / 2F, y + h - 9, 0x90FFFFFF);
		}
		enmarcar(p, x, y, w, h, luz);
	}

	/** El de su rango no se escribe en el chat. */
	private void enElChat(Pintor p, float x, float y, float w, Boton mira) {
		p.caja(x, y, w, CHAT, 12, 0xE60A0E24);
		p.caja(x, y, w, 14, 0, 0xE60A0E24);
		p.caja(x, y, w, 1, 0, 0x30FFFFFF);
		LocalPlayer yo = Minecraft.getInstance().player;
		float cx = x + 10, medio = y + CHAT / 2, fin = x + w - 10;
		if (yo != null) {
			p.cara(yo.getSkin().body().texturePath(), true, cx, medio - 9, 18, 4, 0xFF000000);
		}
		cx += 25;
		String titulo = deRango(mira) ? null : nombre(mira), saludo = "¡Hola!", mote = Minecraft.getInstance().getUser().getName();
		float tw = titulo == null ? 0 : p.mide("gruesa_10", titulo) + 14, libre = fin - cx - (titulo == null ? 0 : tw + 7) - p.mide("fina_12", saludo) - 7;
		p.desde("gruesa_13", mote, cx, medio + 4.5F, libre, 0xFFFFFFFF);
		cx += Math.min(libre, p.mide("gruesa_13", mote)) + 7;
		if (titulo != null) {
			p.caja(cx, medio - 8, tw, 16, 7, ARGB.srgbLerp(.27F, PASTILLA, color(mira)));
			p.matizado("gruesa_10", titulo, cx + 7, medio + 3.5F, tw, color(mira));
			cx += tw + 7;
		}
		p.texto("fina_12", saludo, cx, medio + 4, 0xFFFFFFFF);
	}

	// ---- La que se mira ----

	/** @param dibujo si lleva el suyo: cuando la escena ocupa toda la altura, no hace falta */
	private void ficha(Pintor p, float x, float y, float w, float h, boolean dibujo, Boton mira) {
		VentanaPropia.hueco(p, x, y, w, h);
		int color = color(mira);
		boolean falta = en(mira, "FALTA");
		float[] va = avance(mira);
		float tx = x + (dibujo ? 76 : 14), tw = w - (tx - x) - 12;
		if (dibujo) {
			p.imagenDe("escena/brillo", x - 4, y - 6, 88, 84, ARGB.color(96, color));
			this.dibujo(p, mira, false, x + 40, y + 36, titulo(mira) ? 50 : 62, 50, 0xFFFFFFFF);
		}
		if (mira.marcas.containsKey("suena")) {
			float an = p.mide("gruesa_10", "Escuchar") + 26;
			this.macizo(p, this.escuchar, Color.OTRO, "Escuchar", x + w - 12 - an, y + 10, an, 24);
			tw -= an + 8;
		}
		String estado = this.estado(mira);
		int letra = !falta ? VentanaPropia.VERDE : mira.marcas.get("pie").startsWith("¤") ? VentanaPropia.ACOMPANA : VentanaPropia.ORO;
		if (dibujo) {
			p.matizado("gruesa_18", nombre(mira), tx, y + 29, tw, letra(mira));
			p.desde("fina_12", estado, tx, y + 47, x + w - 12 - tx, letra);
		} else {
			float ancho = p.mide("gruesa_13", estado);
			p.matizado("gruesa_18", nombre(mira), tx, y + 29, tw - ancho - 10, letra(mira));
			p.texto("gruesa_13", estado, x + w - 14 - ancho, y + 28, letra);
		}
		if (va != null) {
			barra(p, tx, y + (dibujo ? 54 : 38), dibujo ? tw : w - 28, 5, va[0] / va[1], color);
		}
		this.explicacion.pintar(p, mira.ayuda == null ? "" : mira.ayuda, x + 13, y + (dibujo ? 67 : va != null ? 48 : 41), w - 26, 2, false, VentanaPropia.BLANCO);
		this.boton(p, x + 12, y + h - 50, w - 24, 40, mira);
	}

	/** En qué punto está. El precio no se repite: ya está en el botón y en su tarjeta. */
	private String estado(Boton b) {
		String pie = b.marcas.get("pie");
		if (en(b, "FALTA")) {
			return !pie.startsWith("¤") ? pie : this.cual == Apartado.OBJETOS ? "Se vende por " + pie : "Vista previa"; // El botón de un objeto lleva a su tienda.
		}
		if (this.cual == Apartado.ENTRADAS) {
			return en(b, "EN_USO") ? "En tus parcelas" : b.marcas.containsKey("serie") ? "De serie" : "Es tuya";
		}
		return pie.equals("En uso") ? "Lo llevas puesto" : this.cual == Apartado.TITULOS ? "Es tuyo" : pie;
	}

	// ---- Todas ----

	/** Un renglón: las piezas de un grupo, o las de dos que caben juntos. @param nombre si encima va el de su grupo */
	private record Fila(List<List<Boton>> trozos, boolean nombre, boolean entera) {
		int cuantas() {
			return this.trozos.stream().mapToInt(List::size).sum();
		}
	}

	private List<Fila> filas(List<Boton> l, int columnas) {
		Map<String, List<Boton>> grupos = new LinkedHashMap<>();
		for (Boton b : l) {
			grupos.computeIfAbsent(b.marcas.get("grupo"), g -> new ArrayList<>()).add(b);
		}
		List<Fila> filas = new ArrayList<>();
		for (List<Boton> g : grupos.values()) {
			Fila antes = filas.isEmpty() ? null : filas.getLast();
			if (this.cual.columnas > 0 && antes != null && antes.entera && antes.trozos.size() == 1 && antes.cuantas() + g.size() <= columnas + 1) {
				antes.trozos.add(g);
				continue;
			}
			List<Boton> suyas = null;
			for (Boton b : g) {
				// El título de su rango va solo en su fila, con sitio para lo que le falta.
				if (suyas == null || suyas.size() == columnas || deRango(suyas.getFirst()) || deRango(b)) {
					filas.add(new Fila(new ArrayList<>(List.of(suyas = new ArrayList<>())), b == g.getFirst(), g.size() <= columnas));
				}
				suyas.add(b);
			}
		}
		return filas;
	}

	private float entre() {
		return this.cual.columnas == 0 ? HUECO : AIRE;
	}

	/** Lo que ocupan los nombres de los grupos y los huecos. */
	private float fijo(List<Fila> filas) {
		int nombres = (int) filas.stream().filter(Fila::nombre).count();
		return nombres * NOMBRE + (nombres - 1) * ENTRE + (filas.size() - nombres) * this.entre();
	}

	/** El alto que le tocaría a cada pieza en ese sitio. */
	private float cabe(List<Fila> filas, float h) {
		return (h - this.fijo(filas)) / filas.size();
	}

	private void lista(Pintor p, float x, float y, float w, float h, List<Boton> l, List<Fila> filas, int columnas) {
		boolean tarjetas = this.cual.columnas == 0;
		float[] altos = tarjetas ? TARJETA : CASILLA;
		float entre = this.entre(), cabe = this.cabe(filas, h), alto = cabe < altos[0] ? altos[1] : Math.min(cabe, altos[2]), largo = this.fijo(filas) + filas.size() * alto;
		this.sobra = Math.max(0, largo - h);
		if (!this.abierta) {
			this.abierta = true;
			this.alcanzar(filas, alto, entre, h);
		}
		bajado = Mth.clamp(bajado, 0, this.sobra);
		boolean corre = this.sobra > .5F;
		if (corre) {
			p.recortar(x - 4, y - 2, w + 8, h + 4);
		}
		float cy = y - bajado, ancho = (w - (columnas - 1) * AIRE) / columnas;
		Runnable ultima = () -> {
		};
		for (Fila f : filas) {
			cy += f == filas.getFirst() ? 0 : f.nombre ? ENTRE : entre;
			int n = f.cuantas();
			float cada = f.trozos.size() == 1 ? ancho : Math.min(ancho, (w - (n - 2) * AIRE - SEPARA) / n), cx = x, techo = cy + (f.nombre ? NOMBRE : 0);
			for (List<Boton> t : f.trozos) {
				float suyo = t.size() * (cada + AIRE) - AIRE;
				if (f.nombre) {
					this.grupo(p, t.getFirst().marcas.get("grupo"), l, cx, cy, f.trozos.size() == 1 ? w : t == f.trozos.getLast() ? x + w - cx : suyo);
				}
				for (Boton b : t) {
					// El de su rango ocupa la fila entera, y la última de las entradas, lo que sobre.
					float an = tarjetas && deRango(b) || this.cual == Apartado.ENTRADAS && b == l.getLast() ? x + w - cx : cada, bx = cx;
					Runnable dibuja = () -> {
						if (tarjetas) {
							this.tarjeta(p, b, bx, techo, an, alto, y, y + h);
						} else {
							this.casilla(p, b, bx, techo, an, alto, y, y + h);
						}
					};
					if (b == this.elegida) { // Sale por delante de las demás.
						ultima = dibuja;
					} else {
						dibuja.run();
					}
					cx += an + AIRE;
				}
				cx += SEPARA - AIRE;
			}
			cy = techo + alto;
		}
		ultima.run();
		if (corre) {
			p.sinRecortar();
			float largoBarra = h * h / largo;
			p.caja(x + w + 5, y, 3, h, 1.5F, 0x40060A1C);
			p.caja(x + w + 5, y + (h - largoBarra) * bajado / this.sobra, 3, largoBarra, 1.5F, VentanaPropia.FILO);
		}
	}

	/** El nombre de un grupo y cuántas tiene de él. */
	private void grupo(Pintor p, String nombre, List<Boton> todas, float x, float y, float w) {
		List<Boton> suyas = todas.stream().filter(b -> b.marcas.get("grupo").equals(nombre) && !b.marcas.containsKey("serie")).toList();
		String van = suyas.stream().filter(b -> !en(b, "FALTA")).count() + " de " + suyas.size();
		VentanaPropia.seccion(p, nombre, x, y + 12, w - p.mide("fina_12", van) - 10);
		p.texto("fina_12", van, x + w - p.mide("fina_12", van), y + 12, VentanaPropia.SUAVE);
	}

	/** Al abrir, que se vea la elegida. */
	private void alcanzar(List<Fila> filas, float alto, float entre, float h) {
		float cy = 0;
		for (Fila f : filas) {
			cy += f == filas.getFirst() ? 0 : f.nombre ? ENTRE : entre;
			float techo = cy + (f.nombre ? NOMBRE : 0);
			if (f.trozos.stream().anyMatch(t -> t.contains(this.elegida)) && (cy < bajado || techo + alto > bajado + h)) {
				bajado = techo - (h - alto) / 2;
			}
			cy = techo + alto;
		}
	}

	@Override
	boolean rueda(float cuanto) {
		bajado = Mth.clamp(bajado - 34 * cuanto, 0, this.sobra);
		return this.sobra > .5F;
	}

	/** El botón, en lo que se ve de la lista. @return si se ve algo */
	private boolean colocar(Boton b, float x, float y, float w, float h, float techo, float suelo) {
		float arriba = Math.max(y, techo), abajo = Math.min(y + h, suelo);
		b.visible = abajo - arriba > 4;
		if (b.visible) {
			this.ventana.colocar(b, x, arriba, w, abajo - arriba);
		}
		return b.visible;
	}

	/** @param vivo cuánto color lleva mientras no es la elegida */
	private void fondo(Pintor p, Boton b, float x, float y, float w, float h, float vivo, boolean claro) {
		int color = color(b);
		float baja = 1.5F * b.hundido, s = b.sobre;
		carta(p, x, y + baja, w, h - baja, 9, color, ARGB.srgbLerp(vivo + .12F * s, VentanaPropia.CARTA, color), ARGB.srgbLerp(vivo * .4F + .08F * s, VentanaPropia.HUNDIDA, color),
			ARGB.srgbLerp(s, en(b, "EN_USO") ? VentanaPropia.VERDE : ARGB.srgbLerp(claro ? .35F : .12F, VentanaPropia.FILO, color), 0xFFFFFFFF), this.destaca(b));
	}

	/** Lo que tiene y lo que puede conseguir aquí mismo, comprándolo o con los vales que lleva. Los objetos se compran en su tienda. */
	private boolean claro(Boton b) {
		float[] va = avance(b);
		return !en(b, "FALTA") || this.cual != Apartado.OBJETOS && b.marcas.get("pie").startsWith("¤") || va != null && va[0] >= va[1];
	}

	/** El de una pieza. Los objetos se dibujan como en el inventario. */
	private void dibujo(Pintor p, Boton b, boolean entrada, float cx, float cy, float w, float h, int color) {
		if (this.cual == Apartado.OBJETOS) {
			p.objeto(this.objetos.computeIfAbsent(b, VitrinaPropia::suObjeto), cx, cy, Math.round(Math.min(w, h)), color);
		} else {
			DibujoDePieza.pintar(p, b.marcas.get("pieza"), entrada, cx, cy, w, h, color);
		}
	}

	/** Lo que aún no ha conseguido, apagado. */
	private int apagado(Boton b, boolean claro) {
		return claro ? 0xFFFFFFFF : ARGB.srgbLerp(Math.max(b.sobre, this.destaca(b)), 0xA8B4BCDA, 0xFFFFFFFF);
	}

	/** Un título. */
	private void tarjeta(Pintor p, Boton b, float x, float y, float w, float h, float techo, float suelo) {
		if (!this.colocar(b, x, y, w, h, techo, suelo)) {
			return;
		}
		boolean puesto = en(b, "EN_USO"), suyo = !en(b, "FALTA"), rango = deRango(b);
		String pie = b.marcas.get("pie");
		boolean vende = pie.startsWith("¤"), claro = claro(b);
		float e = this.destaca(b);
		int color = color(b), lado = Math.round(Math.min(h - 8, 36) + 2 * SALE * e);
		x -= SALE * e;
		y -= SALE * e;
		w += 2 * SALE * e;
		h += 2 * SALE * e;
		int halo = Math.round(lado * 1.7F);
		float baja = 1.5F * b.hundido, cx = x + 7 + lado / 2F, base = y + baja + h / 2;
		this.fondo(p, b, x, y, w, h, suyo ? .26F : vende ? .15F : .05F, claro);
		p.imagenDe("escena/brillo", cx - halo / 2F, base - halo / 2F, halo, halo, ARGB.color(Math.round((claro ? 74 : 26) + 70 * b.sobre), color));
		DibujoDePieza.pintar(p, b.marcas.get("pieza"), false, cx, base - 1.5F * b.sobre, lado, lado, apagado(b, claro));
		float tx = x + 7 + lado + 8, tw = (rango ? w * .46F : w) - lado - 15 - 7;
		p.matizado("gruesa_13", nombre(b), tx, base - 2, tw, e > .5F ? VentanaPropia.BLANCO : claro ? color : ARGB.srgbLerp(.45F, VentanaPropia.SUAVE, color));
		float[] va = avance(b);
		String dice = puesto ? "En uso" : suyo && !rango && !pie.startsWith("Hasta") ? "Tuyo" : pie;
		p.desde("gruesa_10", dice, tx, base + 12, tw, ARGB.srgbLerp(e, puesto ? VentanaPropia.VERDE : suyo ? VentanaPropia.ACOMPANA : vende ? VentanaPropia.ORO : VentanaPropia.SUAVE, 0xFFF4F0E4));
		if (rango && va != null) {
			float bx = x + w * .48F, bw = x + w - 12 - bx;
			String t = b.ayuda == null ? "" : b.ayuda.substring(b.ayuda.indexOf('.') + 1).strip();
			p.desde("fina_12", t, bx, base - 2, bw, ARGB.srgbLerp(e, VentanaPropia.SUAVE, VentanaPropia.BLANCO));
			barra(p, bx, base + 6, bw, 6, va[0] / va[1], ARGB.srgbLerp(e, color, VentanaPropia.BLANCO));
		} else if (va != null) {
			float desde = tx + p.mide("gruesa_10", dice) + 7, bw = x + w - 9 - desde;
			if (bw > 18) {
				barra(p, desde, base + 6.5F, bw, 4, va[0] / va[1], ARGB.srgbLerp(e, color, VentanaPropia.BLANCO));
			}
		}
	}

	/** Lo demás: su dibujo y, si cabe, su nombre; lo que le falta, en una barra. */
	private void casilla(Pintor p, Boton b, float x, float y, float w, float h, float techo, float suelo) {
		if (!this.colocar(b, x, y, w, h, techo, suelo)) {
			return;
		}
		boolean entrada = this.cual == Apartado.ENTRADAS, puesta = en(b, "EN_USO"), suya = !en(b, "FALTA");
		boolean claro = claro(b);
		int color = color(b);
		float[] va = avance(b);
		float e = this.destaca(b);
		x -= SALE * e;
		y -= SALE * e;
		w += 2 * SALE * e;
		h += 2 * SALE * e;
		float baja = 1.5F * b.hundido, cx = x + w / 2, abajo = entrada ? 34 : h >= CON_NOMBRE ? 30 : va == null ? 2 : 8, dh = h - abajo - 6, cy = y + baja + 4 + dh / 2;
		this.fondo(p, b, x, y, w, h, suya ? .30F : claro ? .15F : .05F, claro);
		int halo = Math.round(Math.min(w, h) * 1.3F);
		p.imagenDe("escena/brillo", cx - halo / 2F, cy - halo / 2F, halo, halo, ARGB.color(Math.round((claro ? 84 : 26) + 70 * b.sobre), color));
		float crece = 1 + .05F * Math.max(b.sobre, e);
		this.dibujo(p, b, entrada, cx, cy - 1.5F * b.sobre, (w - 6) * crece, dh * crece, apagado(b, claro));
		if (entrada) {
			p.centrado("gruesa_13", nombre(b), cx, y + baja + h - 20, w - 8, VentanaPropia.BLANCO);
			p.centrado("gruesa_10", puesta ? "En uso" : suya ? b.marcas.containsKey("serie") ? "De serie" : "Tuya" : b.marcas.get("pie"), cx, y + baja + h - 7, w - 8, ARGB.srgbLerp(e, puesta ? VentanaPropia.VERDE : suya ? VentanaPropia.ACOMPANA : VentanaPropia.ORO, 0xFFF4F0E4));
		} else if (h >= CON_NOMBRE) {
			// Con una palabra larga, la letra fina, que ocupa menos, y cada palabra en su línea: si aun así no cabe, se encoge.
			float cabe = w - 6;
			boolean larga = Arrays.stream(nombre(b).split(" ")).anyMatch(t -> p.mide("gruesa_10", t) > cabe);
			String letra = larga ? "fina_10" : "gruesa_10";
			List<String> l = larga ? List.of(nombre(b).split(" ", 2)) : p.partir(letra, nombre(b), w - 6, 2);
			for (int i = 0; i < l.size(); i++) {
				p.centrado(letra, l.get(i), cx, y + baja + h - 21 + 11 * i + (l.size() == 1 ? 5 : 0), w - 4, suya || e > .5F ? VentanaPropia.BLANCO : VentanaPropia.ACOMPANA);
			}
		}
		if (va != null && !entrada) {
			barra(p, x + 7, y + baja + h - 7, w - 14, 3, va[0] / va[1], ARGB.srgbLerp(e, color, VentanaPropia.BLANCO));
		}
		if (puesta && !entrada) {
			hecho(p, x + w - 11, y + baja + 11, 14);
		}
	}
}
