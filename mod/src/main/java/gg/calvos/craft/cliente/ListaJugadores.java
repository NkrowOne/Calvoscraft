package gg.calvos.craft.cliente;

import gg.calvos.craft.Bedrock;
import gg.calvos.craft.red.ListaPayload;
import gg.calvos.craft.red.ListaPayload.Lugar;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.util.ARGB;
import net.minecraft.util.Util;

/**
 * La lista de jugadores (tecla Tab): un panel como el de «Mi perfil», con una fila por jugador. Lo que no sabe el juego lo manda el servidor (juego/Lista.java).
 * Las medidas van en las unidades de {@link Pintor}. En una ventana estrecha se van, en este orden, el letrero del launcher o de Bedrock (queda su icono), el lugar, la conexión y el título ({@link Columnas}); en una baja, las filas se acercan y, si aun así no caben, se recorren con la rueda del ratón.
 */
public final class ListaJugadores {
	private static final int BLANCO = 0xFFF4F7FF, SUAVE = 0xFFA5B4D4, APAGADO = 0xFF7283AB, ORO = 0xFFFFCC4D, VERDE = 0xFF58C47A, CORAL = 0xFFF77575;
	private static final int BARRA = 0xFF2B5C9E, BARRA2 = 0xFF1C3F75, NOCHE = 0xFF131D38, NOCHE2 = 0xFF0F172D, PIE_FONDO = 0xFF0A1022, CARTA = 0xFF1C2947, PROPIA = 0xFF24477F;
	private static final int CABECERA = 58, PIE = 42, MARGEN = 14, AIRE = 10, HUECO = 3, FILA = 30, FILA_MINIMA = 22;
	/** Hasta cuántos jugadores caben en una sola columna. */
	private static final int UNA_COLUMNA = 12;
	/** Con menos ancho no cabría un nombre largo. */
	private static final int ESTRECHA = 160;
	private static final int LUGAR_ICONO = 16, ORIGEN_ICONO = 15, ESCUDO = 14, AMIGO = 17;
	/** Desde dónde juega cada uno. */
	private static final Origen LAUNCHER = new Origen("launcher", "Launcher", "CalvosCraft", ORO);
	private static final List<Origen> BEDROCK = Arrays.stream(Bedrock.Aparato.TODOS).map(a -> new Origen(a.dibujo, "Minecraft", "Bedrock", BLANCO)).toList();
	/** Lo que tarda en aparecer, en milisegundos. */
	private static final float ENTRADA = 220;
	private static final Map<Lugar, Sitio> SITIOS = Map.of(
		Lugar.ENTRANDO, new Sitio("Entrando", "ausente", APAGADO), Lugar.CIUDAD, new Sitio("Ciudad", "ciudad", 0xFF5EB2F5), Lugar.PARCELA, new Sitio("Parcela", "parcela", VERDE),
		Lugar.VISITA, new Sitio("Visita", "parcela", 0xFF6FD6C0), Lugar.SALVAJE, new Sitio("Exterior", "salvaje", 0xFFF0A429), Lugar.NETHER, new Sitio("Nether", "nether", CORAL),
		Lugar.END, new Sitio("End", "end", 0xFF6FD6C0), Lugar.JUEGOS, new Sitio("Juegos", "juegos", 0xFFC79BFF)
	);
	private static final Dato[] DATOS = {new Dato("minecraft.calvos.gg", "servidor", 28, 14), new Dato("/discord", "discord", 24, 18), new Dato("Escribe /ayuda", "written_book", 24, 0)};
	private static final Sitio AUSENTE = new Sitio("Ausente", "ausente", APAGADO);

	private static Map<UUID, ListaPayload.Jugador> fichas;
	private static int plazas;
	/** Cuánto se ha bajado la lista, a dónde va y hasta dónde se puede bajar. */
	private static float bajada;
	private static float destino;
	private static float tope;
	private static boolean abierta;
	private static long inicio;
	private static long ultimo;

	private record Sitio(String nombre, String icono, int color) {
	}

	/** El letrero va en dos líneas, para que quepa en cualquier fila. */
	private record Origen(String icono, String arriba, String abajo, int color) {
	}

	/** Un dato del pie y las medidas de su dibujo. Sin alto, es un objeto de Minecraft. */
	private record Dato(String texto, String icono, int ancho, int alto) {
	}

	/** Lo que se enseña en cada fila además de la cara y el nombre, de más a menos. Es igual en todas, para que queden alineadas; el título, lo último en irse, se quita solo donde no cabe. */
	private enum Columnas {
		TODO(true, true, true, true), SIN_LETRERO(true, true, true, false), SIN_LUGAR(false, true, true, false), SIN_CIFRA(false, true, false, false), SIN_CONEXION(false, false, false, false);

		final boolean lugar;
		final boolean conexion;
		final boolean cifra;
		/** El nombre del launcher o de Bedrock; sin él, queda su icono. */
		final boolean letrero;

		Columnas(boolean lugar, boolean conexion, boolean cifra, boolean letrero) {
			this.lugar = lugar;
			this.conexion = conexion;
			this.cifra = cifra;
			this.letrero = letrero;
		}

		/** Lo que ocupan a la derecha del nombre, con su margen. */
		int derecha(Pintor p) {
			return 9 + this.conexion(p) + (this.lugar ? LUGAR_ICONO + anchoLugar(p) + 18 : 0) + this.origen(p);
		}

		/** Si nadie lleva ninguno, no se le guarda sitio. */
		int origen(Pintor p) {
			return !conOrigen() ? 0 : ORIGEN_ICONO + (this.letrero ? 5 + p.mide("gruesa_8", LAUNCHER.abajo) + 22 : this.conexion ? 14 : 3);
		}

		int conexion(Pintor p) {
			return this.cifra ? 16 + p.mide("fina_10", "999 ms") + 10 : this.conexion ? 11 + 12 : 0;
		}
	}

	private ListaJugadores() {
	}

	/** @param lista lo que manda el servidor, o null al salir de él */
	static void recibir(ListaPayload lista) {
		fichas = lista == null ? null : lista.jugadores().stream().collect(Collectors.toMap(ListaPayload.Jugador::id, Function.identity(), (a, b) -> b));
		plazas = lista == null ? 0 : lista.plazas();
	}

	/** Al soltar la tecla, la próxima vez vuelve a aparecer desde el principio. */
	static void tic(Minecraft mc) {
		abierta &= mc.options.keyPlayerList.isDown();
	}

	/** @return falso si se debe ver la de Minecraft, como en otro servidor */
	public static boolean dibujar(GuiGraphicsExtractor g) {
		Minecraft mc = Minecraft.getInstance();
		if (fichas == null || mc.player == null) {
			return false;
		}
		long ahora = Util.getMillis();
		if (!abierta) {
			abierta = true;
			inicio = ultimo = ahora;
			bajada = destino = 0;
		}
		bajada += (destino - bajada) * (1 - (float) Math.exp((ultimo - ahora) / 60F));
		ultimo = ahora;
		float falta = 1 - Math.min(1, (ahora - inicio) / ENTRADA);
		falta *= falta * falta;
		List<PlayerInfo> jugadores = mc.player.connection.getListedOnlinePlayers().stream().sorted(Comparator.comparing((PlayerInfo j) -> !ficha(j).amigo()).thenComparing(j -> j.getProfile().name(), String.CASE_INSENSITIVE_ORDER)).toList();
		if (mc.gui.screen() == null) {
			g.blurBeforeThisStratum(); // Una ventana abierta ya desenfoca, y el juego solo lo permite una vez.
		}
		Pintor p = new Pintor(g);
		p.alfa = 1 - falta;
		panel(p, jugadores, falta, mc.player.getUUID());
		p.fin();
		return true;
	}

	/** La rueda del ratón mueve la lista si no cabe entera. @return si ha servido para eso y no debe cambiar el objeto de la mano */
	public static boolean rueda(double pasos) {
		if (tope <= 0 || !abierta || Minecraft.getInstance().gui.screen() != null) {
			return false;
		}
		destino = Math.clamp(destino - (float) pasos * (FILA_MINIMA + HUECO) * 2, 0, tope);
		return true;
	}

	private static void panel(Pintor p, List<PlayerInfo> jugadores, float falta, UUID yo) {
		int n = jugadores.size(), cols = n > UNA_COLUMNA && anchoFila(p, 2) >= ESTRECHA ? 2 : 1, hueco = Math.max(FILA_MINIMA, p.alto - 20 - CABECERA - PIE - 2 * MARGEN);
		Columnas columnas = columnas(p, jugadores, anchoFila(p, cols));
		// En una ventana estrecha y alta, mejor una sola columna con todo que dos recortadas.
		if (cols == 2 && columnas != Columnas.TODO && n * (FILA_MINIMA + HUECO) - HUECO <= hueco && columnas(p, jugadores, anchoFila(p, 1)).ordinal() < columnas.ordinal()) {
			cols = 1;
			columnas = columnas(p, jugadores, anchoFila(p, 1));
		}
		int filas = (n + cols - 1) / cols, w = anchoFila(p, cols), ancho = cols * w + (cols - 1) * AIRE + 2 * MARGEN;
		int h = Math.clamp((hueco + HUECO) / Math.max(1, filas) - HUECO, FILA_MINIMA, FILA);
		int todas = filas * (h + HUECO) - HUECO, vista = Math.min(todas, hueco), alto = CABECERA + 2 * MARGEN + vista + PIE;
		float x0 = (p.ancho - ancho) / 2F, y0 = Math.max(10, (p.alto - alto) / 2F - 14) - falta * 16;
		tope = todas - vista;
		bajada = Math.clamp(bajada, 0, tope);
		destino = Math.clamp(destino, 0, tope);
		p.caja(0, 0, p.ancho, p.alto, 0, 0x660A1022);
		p.caja(x0 - 1, y0 + 3, ancho + 2, alto + 1, 16, 0x55000000);
		p.caja(x0, y0, ancho, alto, 15, PIE_FONDO);
		p.caja(x0, y0 + CABECERA, ancho, alto - CABECERA - PIE, 0, NOCHE, NOCHE2, false);

		float lista = y0 + CABECERA + MARGEN;
		p.recortar(x0, lista - 4, ancho, vista + 8);
		for (int i = 0; i < n; i++) {
			float y = lista + i % filas * (h + HUECO) - bajada;
			if (y + h > lista - 4 && y < lista + vista + 4) {
				fila(p, jugadores.get(i), x0 + MARGEN + i / filas * (w + AIRE), y, w, h, columnas, jugadores.get(i).getProfile().id().equals(yo));
			}
		}
		p.sinRecortar();
		if (tope > 0) {
			barra(p, x0, lista, ancho, vista, todas);
		}
		cabecera(p, x0, y0, ancho, n);
		pie(p, x0, y0 + alto - PIE, ancho);
	}

	private static int anchoFila(Pintor p, int cols) {
		return Math.min(cols == 2 ? conOrigen() ? 456 : 390 : 560, (p.ancho - 12 - 2 * MARGEN - (cols - 1) * AIRE) / cols);
	}

	/** Lo máximo que cabe en una fila de ese ancho sin cortar ningún nombre ni título. */
	private static Columnas columnas(Pintor p, List<PlayerInfo> jugadores, int w) {
		for (Columnas c : Columnas.values()) {
			if (jugadores.stream().allMatch(j -> anchoNombre(p, j) <= w - c.derecha(p) + (origen(ficha(j)) != null ? 0 : c.origen(p)))) {
				return c;
			}
		}
		return Columnas.SIN_CONEXION;
	}

	/** Hasta el final del título. */
	private static int anchoNombre(Pintor p, PlayerInfo j) {
		ListaPayload.Jugador f = ficha(j);
		return 6 + FILA - 10 + 8 + (f.admin() ? ESCUDO : 0) + (f.amigo() ? AMIGO : 0) + p.mide("gruesa_13", j.getProfile().name()) + 9 + (f.titulo().isEmpty() ? 0 : anchoTitulo(p, f) + 6);
	}

	private static Origen origen(ListaPayload.Jugador f) {
		return f.bedrock() != null ? BEDROCK.get(f.bedrock().ordinal()) : f.launcher() ? LAUNCHER : null;
	}

	private static boolean conOrigen() {
		return fichas.values().stream().anyMatch(f -> origen(f) != null);
	}

	private static int anchoLugar(Pintor p) {
		return SITIOS.values().stream().mapToInt(s -> p.mide("fina_10", s.nombre)).max().orElse(0);
	}

	private static int anchoTitulo(Pintor p, ListaPayload.Jugador f) {
		return p.mide("gruesa_10", f.titulo()) + 14;
	}

	/** Quien acaba de llegar puede salir antes de que el servidor cuente algo de él. */
	private static ListaPayload.Jugador ficha(PlayerInfo j) {
		UUID id = j.getProfile().id();
		return fichas.getOrDefault(id, new ListaPayload.Jugador(id, Lugar.NINGUNO, false, false, false, null, false, "", 0));
	}

	/** La barra de desplazamiento, y un velo donde la lista continúa. */
	private static void barra(Pintor p, float x0, float y, int ancho, int vista, int todas) {
		int velo = Math.round(Math.min(1, bajada / 20) * 255), velo2 = Math.round(Math.min(1, (tope - bajada) / 20) * 255);
		p.caja(x0 + 2, y - 4, ancho - 14, 18, 0, velo << 24 | NOCHE & 0xFFFFFF, NOCHE & 0xFFFFFF, false);
		p.caja(x0 + 2, y + vista - 14, ancho - 14, 18, 0, NOCHE2 & 0xFFFFFF, velo2 << 24 | NOCHE2 & 0xFFFFFF, false);
		float largo = Math.max(28, (float) vista * vista / todas), x = x0 + ancho - MARGEN / 2F - 2;
		p.caja(x, y, 4, vista, 2, 0x26A5B4D4);
		p.caja(x, y + (vista - largo) * bajada / tope, 4, largo, 2, 0xFF7FB0E6, 0xFF3F74BD, false);
	}

	/** El logotipo y cuántos hay; la línea de abajo enseña cuántas plazas están ocupadas. */
	private static void cabecera(Pintor p, float x0, float y0, int ancho, int n) {
		p.caja(x0, y0, ancho, 40, 15, BARRA, BARRA2, true);
		p.caja(x0, y0 + 18, ancho, CABECERA - 18, 0, BARRA, BARRA2, true);
		p.imagen("logo", x0 + 18, y0 + 11, 157, 34, 0xFFFFFFFF);
		float x = x0 + ancho - 18;
		String max = "/" + plazas, cuantos = Integer.toString(n), que = n == 1 ? "jugador" : "jugadores";
		p.texto("gruesa_10", que, x - p.mide("gruesa_10", que), y0 + 45, 0xFFE6F0FB);
		x -= p.mide("gruesa_13", max);
		p.texto("gruesa_13", max, x, y0 + 32, 0xFFD3E4F6);
		p.texto("gruesa_26", cuantos, x - p.mide("gruesa_26", cuantos) - 2, y0 + 32, 0xFFFFFFFF);
		p.caja(x0, y0 + CABECERA - 3, ancho, 3, 0, 0x4D0B1C40);
		p.caja(x0, y0 + CABECERA - 3, ancho * Math.min(1F, (float) n / Math.max(1, plazas)), 3, 0, 0xFFFFE08A, ORO, true);
	}

	/** Datos útiles, repartidos a lo ancho; si no caben los tres, los primeros. */
	private static void pie(Pintor p, float x0, float y0, int ancho) {
		int cuantos = DATOS.length;
		while (cuantos > 1 && Arrays.stream(DATOS, 0, cuantos).mapToInt(d -> anchoDato(p, d)).sum() + 24 * (cuantos - 1) > ancho - 2 * MARGEN) {
			cuantos--;
		}
		float hueco = (ancho - Arrays.stream(DATOS, 0, cuantos).mapToInt(d -> anchoDato(p, d)).sum()) / (cuantos + 1F), x = x0 + hueco, centro = y0 + PIE / 2F;
		for (int i = 0; i < cuantos; i++) {
			Dato d = DATOS[i];
			if (d.alto == 0) {
				p.objeto(d.icono, x, centro, d.ancho);
			} else {
				p.imagen(d.icono, x, centro - d.alto / 2F, d.ancho, d.alto, 0xFFFFFFFF);
			}
			p.texto("gruesa_13", d.texto, x + d.ancho + 9, centro + 4.5F, BLANCO);
			x += anchoDato(p, d) + hueco;
		}
	}

	private static int anchoDato(Pintor p, Dato d) {
		return d.ancho + 9 + p.mide("gruesa_13", d.texto);
	}

	private static void fila(Pintor p, PlayerInfo j, float x, float y, int w, int h, Columnas columnas, boolean propia) {
		ListaPayload.Jugador f = ficha(j);
		int fondo = propia ? PROPIA : CARTA, cara = h > 24 ? h - 10 : h - 5;
		p.caja(x, y, w, h, 7, fondo);
		if (propia) {
			p.borde(x, y, w, h, 7, 1, ARGB.srgbLerp(.45F, fondo | 0xFF000000, 0xFFFFFFFF));
		}
		float centro = y + h / 2F, tx = x + 6 + cara + 8;
		p.cara(j.getSkin().body().texturePath(), j.showHat(), x + 6, y + (h - cara) / 2F, cara, 4, fondo);

		// De derecha a izquierda: conexión, lugar y, en lo que queda, el nombre y su título.
		if (columnas.conexion) {
			conexion(p, j.getLatency(), x + w - 9, centro, columnas.cifra);
		}
		float fin = x + w - columnas.derecha(p);
		Sitio sitio = f.ausente() && f.lugar() != Lugar.ENTRANDO ? AUSENTE : SITIOS.get(f.lugar());
		if (sitio != null && columnas.lugar) {
			float lx = fin + columnas.origen(p);
			p.imagen(sitio.icono, lx, centro - 5.5F, 11, 11, sitio.color);
			p.texto("fina_10", sitio.nombre, lx + LUGAR_ICONO, centro + 4, sitio == AUSENTE ? APAGADO : SUAVE);
		}
		Origen origen = origen(f);
		if (origen == null) {
			fin += columnas.origen(p); // El sitio que no usa sirve para su nombre y su título.
		} else {
			int lado = ORIGEN_ICONO + (origen == LAUNCHER ? 0 : 2); // Un objeto suelto se ve menor que el logotipo, que va en su recuadro.
			p.imagen(origen.icono, fin - (lado - ORIGEN_ICONO) / 2F, centro - lado / 2F, lado, lado, 0xFFFFFFFF);
			if (columnas.letrero) {
				p.texto("gruesa_8", origen.arriba, fin + ORIGEN_ICONO + 5, centro - 1.5F, SUAVE);
				p.texto("gruesa_8", origen.abajo, fin + ORIGEN_ICONO + 5, centro + 7, origen.color);
			}
		}
		if (f.amigo()) {
			p.imagen("amigo", tx, centro - 7, 14, 14, VERDE);
			tx += AMIGO;
		}
		if (f.admin()) {
			p.imagen("escudo", tx, centro - 6, 12, 12, 0xFFFFFFFF);
			tx += ESCUDO;
		}
		String nombre = p.recortar("gruesa_13", j.getProfile().name(), fin - tx);
		tx += p.texto("gruesa_13", nombre, tx, centro + 4.5F, sitio == AUSENTE ? SUAVE : BLANCO) + 9;
		int tw = anchoTitulo(p, f);
		if (!f.titulo().isEmpty() && tx + tw <= fin - (origen != null ? 5 : 0)) {
			p.caja(tx, centro - 7.5F, tw, 15, 7.5F, 0x2E000000 | f.color() & 0xFFFFFF);
			p.matizado("gruesa_10", f.titulo(), tx + 7, centro + 3.5F, tw, 0xFF000000 | f.color());
		}
	}

	/** Tres barras y, si cabe, los milisegundos. Hasta la primera medida, el juego dice 0. */
	private static void conexion(Pintor p, int ms, float x, float centro, boolean conCifra) {
		int llenas = ms <= 0 ? 0 : ms < 80 ? 3 : ms < 160 ? 2 : 1;
		int color = llenas == 3 ? VERDE : llenas == 2 ? ORO : CORAL;
		for (int i = 0; i < 3; i++) {
			float h = 4 + 3 * i;
			p.caja(x - 11 + 4 * i, centro + 5 - h, 3, h, 1, i < llenas ? color : 0x33FFFFFF);
		}
		if (conCifra && ms > 0) {
			String cifra = Math.min(ms, 999) + " ms";
			p.texto("fina_10", cifra, x - 16 - p.mide("fina_10", cifra), centro + 4, SUAVE);
		}
	}
}
