package gg.calvos.craft.juego;

import gg.calvos.craft.PaqueteRecursos;
import gg.calvos.craft.ciudad.Vecinos;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Consumer;
import net.minecraft.advancements.AdvancementHolder;
import net.minecraft.advancements.DisplayInfo;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.ItemAttributeModifiers;
import net.minecraft.world.item.component.ItemLore;

/**
 * «Mi perfil»: el menú del que salen todos los demás del jugador. Dice qué hay pendiente y cuánto ha avanzado, y lleva a las misiones de los vecinos, a las semanales, a
 * «Mi colección» y a los progresos de Minecraft, que aquí se ven con lo que falta y lo que pagan. El dibujo sale de herramientas/generar_menu_coleccion.py.
 */
final class MenuPerfil extends Botonera {
	private static final Lamina LAMINA = MenuColeccion.LAMINA, COMUN = MenuMisiones.LAMINA;
	private static final int CLARO = 0xFFFFFF, SUAVE = 0xA5B4D4, VERDE = 0x7FE09A, ORO = 0xFFD66E, TINTA = 0x3E2608;
	/** Las cuatro filas de casillas de una página de progresos. */
	private static final int CASILLAS = 36;
	/** En el principio: las líneas enteras y lo que hay entre las dos mitades de la última, como en el dibujo. */
	private static final int ENTEROS = 4, MITAD = 90;
	private static final String PREMIO = "Completa cuatro y llévate " + Semana.EXTRA + " monedas más y una tirada gratis";

	/** Las páginas de Minecraft, con el mismo orden que PROGRESOS en el dibujo. */
	private enum Pagina {
		STORY("Supervivencia", Items.IRON_PICKAXE), NETHER("El Nether", Items.BLAZE_POWDER), END("El End", Items.ENDER_EYE), ADVENTURE("Aventura", Items.COMPASS), HUSBANDRY("Granja", Items.WHEAT);

		final String nombre;
		final Item icono;

		Pagina(String nombre, Item icono) {
			this.nombre = nombre;
			this.icono = icono;
		}

		List<AdvancementHolder> logros() {
			return Logros.de(this.name().toLowerCase());
		}
	}

	/**
	 * Una de las líneas.
	 * @param aviso si hay algo que recoger; @param ayuda lo que se lee al pasar el ratón
	 */
	private record Renglon(String nombre, Item icono, String detalle, String cuenta, int van, int todos, boolean aviso, String ayuda, Consumer<ServerPlayer> accion) {
		int color() {
			return this.aviso || this.van >= this.todos ? VERDE : SUAVE;
		}
	}

	private enum Vista {
		INICIO, SEMANA, PROGRESOS
	}

	/** Lo que se ve y, en los progresos, cuál de sus páginas está abierta. */
	private Vista vista;
	private Pagina pagina;
	private int hoja;

	private MenuPerfil(int id, Inventory inventario, ServerPlayer j, Vista vista) {
		super(id, inventario, j);
		this.vista = vista;
		this.colocar();
	}

	static void abrir(ServerPlayer j) {
		abrir(j, Vista.INICIO);
	}

	static void semana(ServerPlayer j) {
		abrir(j, Vista.SEMANA);
	}

	static void progresos(ServerPlayer j) {
		abrir(j, Vista.PROGRESOS);
	}

	private static void abrir(ServerPlayer j, Vista vista) {
		// El título se pide antes de crear el cofre: lo escribe uno de prueba, que no se llega a abrir.
		MenuPerfil m = new MenuPerfil(0, j.getInventory(), j, vista);
		mostrar(j, new SimpleMenuProvider((id, inventario, quien) -> new MenuPerfil(id, inventario, j, vista), m.titulo(vista == Vista.SEMANA ? m.resumen() : "")), m.resumen());
	}

	/** El botón de volver de la cabecera, en ese sitio. */
	static MutableComponent atras(int x) {
		return LAMINA.en(LAMINA.datos.get("atras").getAsString(), x, 18, CLARO);
	}

	// --- Qué se ve --------------------------------------------------------------------------------------------

	/** Cuánto lleva de lo que se ve; en el principio, el total del jugador: capítulos, piezas y progresos. */
	private int[] total() {
		if (this.vista == Vista.PROGRESOS) {
			List<AdvancementHolder> l = this.pagina != null ? this.pagina.logros() : logros();
			return new int[] {this.hechos(l), l.size()};
		}
		List<Renglon> l = this.principio();
		return new int[] {l.get(0).van + l.get(4).van + l.get(5).van, l.get(0).todos + l.get(4).todos + l.get(5).todos};
	}

	private String resumen() {
		if (this.vista == Vista.SEMANA) {
			int van = Semana.hechas(this.jugador.getUUID());
			String lleva = van == 0 ? "" : Semana.completa(this.jugador.getUUID()) ? "Semana completa. El lunes habrá misiones nuevas." : PREMIO + ".";
			return this.tactil ? Vecinos.nombre(Semana.plan().vecino()) + ": «" + Semana.plan().frase() + "» " + (lleva.isEmpty() ? PREMIO + "." : lleva) : lleva.isEmpty() ? Semana.plan().frase() : lleva;
		}
		int[] t = this.total();
		return t[0] * 100 / t[1] + " % completado: " + de(t[0], t[1]);
	}

	/** Lo mismo, al día: la cabecera de Java ya dice cuánto lleva. */
	private void refrescar() {
		this.contestar(this.tactil || this.vista == Vista.SEMANA ? this.resumen() : "");
	}

	private static String de(int van, int todos) {
		return van + " de " + todos;
	}

	private static void aIvy(ServerPlayer j) {
		if (Viajes.enCasa(j)) {
			Seguimiento.buscar(j, "ivy");
		}
	}

	private int hechos(List<AdvancementHolder> l) {
		return (int) l.stream().filter(a -> Logros.tiene(this.jugador, a)).count();
	}

	private static List<AdvancementHolder> logros() {
		List<AdvancementHolder> l = new ArrayList<>();
		for (Pagina p : Pagina.values()) {
			l.addAll(p.logros());
		}
		return l;
	}

	private List<Renglon> principio() {
		ServerPlayer j = this.jugador;
		UUID id = j.getUUID();
		return List.of(this.misiones(id), this.semanales(id), this.hoy(id), this.concurso(id), this.coleccion(), this.deProgresos());
	}

	/** El concurso de construcción: qué paso le toca. Los dos son presentar la obra y votar. */
	private Renglon concurso(UUID id) {
		boolean participa = Concurso.presentada(id) != null, votado = Concurso.voto(id) != null, falta = false;
		String detalle, cuenta;
		int van = (participa ? 1 : 0) + (votado ? 1 : 0);
		switch (Concurso.fase()) {
			case CONSTRUIR -> {
				detalle = participa ? "Ya participas: " + Concurso.tema() : Parcelas.de(id).isEmpty() ? "Consigue una parcela y participa" : "Tema: " + Concurso.tema();
				cuenta = participa ? "Presentada" : "Participa";
			}
			case VOTAR -> {
				falta = !votado && Concurso.puedeVotar(this.jugador);
				detalle = votado ? "Has votado a " + Parcelas.nombre(Concurso.voto(id)) : falta ? "Vota tu obra favorita" : "Visita las obras";
				cuenta = "Hasta las " + Concurso.hasta();
			}
			default -> {
				detalle = "El lunes, un tema nuevo";
				cuenta = "Terminado";
			}
		}
		return new Renglon("Concurso de construcción", Items.BRICKS, detalle, cuenta, van, 2, falta, "Construye el tema de la semana en tu parcela y vota las obras de los demás", q -> this.irse(MenuConcurso::abrir));
	}

	private Renglon misiones(UUID id) {
		int van = 0, todos = 0;
		for (String v : Misiones.vecinos()) {
			van += Misiones.hechos(id, v);
			todos += Misiones.historia(v).capitulos.size();
		}
		String activa = Misiones.activa(id);
		boolean lista = activa != null && Misiones.estado(this.jugador, activa) == Misiones.Estado.LISTA;
		String[] marcha = activa == null ? null : MenuMisiones.enMarcha(this.jugador);
		int quedan = Misiones.quedanHoy(id);
		String detalle = lista ? "Vuelve con " + Misiones.historia(activa).corto + " y cobra" : activa != null ? marcha[0] + (marcha[1].isEmpty() ? "" : ": " + marcha[1])
			: van == todos ? "Todas las historias completadas" : quedan == 0 ? "Mañana podrás continuar" : quedan == 1 ? "Hoy te queda un capítulo" : "Hoy te quedan " + quedan + " capítulos";
		return new Renglon("Misiones", Items.WRITABLE_BOOK, detalle, de(van, todos), van, todos, lista, "Las historias de los vecinos: lo pendiente, lo que pagan y cómo llegar", q -> this.irse(MenuMisiones::libreta));
	}

	private Renglon semanales(UUID id) {
		int van = Semana.hechas(id), bastan = Semana.BASTAN;
		String detalle = van == Semana.TAREAS ? "Las cinco completadas" : Semana.completa(id) ? "Semana completa. Queda una" : van == bastan - 1 ? "Te falta una para completarla" : quedan();
		return new Renglon("Misiones semanales", Items.TARGET, detalle, de(Math.min(van, bastan), bastan), van, bastan, false, PREMIO, q -> this.ver(Vista.SEMANA, null));
	}

	/** Lo que queda de semana. */
	private static String quedan() {
		long quedan = Economia.semana() + 7 - Economia.hoy();
		return quedan == 1 ? "Terminan hoy" : "Quedan " + quedan + " días";
	}

	private List<Renglon> deLaSemana() {
		UUID id = this.jugador.getUUID();
		List<Renglon> l = new ArrayList<>();
		for (int i = 0; i < Semana.TAREAS; i++) {
			l.add(this.semanal(id, i));
		}
		return l;
	}

	private Renglon semanal(UUID id, int i) {
		Semana.Tarea t = Semana.tarea(i);
		int van = Semana.llevo(this.jugador, i), meta = Semana.meta(i), aporte = Semana.delServidor(i) ? Semana.aporte(id) : 0;
		boolean hecha = Semana.hecha(id, i);
		String pista = aporte > 0 ? "Entre todos. Has aportado " + Texto.numero(aporte) : t.pista();
		return new Renglon(
			Semana.que(i), t.icono(), hecha ? "Cobrada: " + Semana.PAGA + " monedas" : pista, hecha ? "Hecha" : Texto.numero(van) + " de " + Texto.numero(meta) + t.cual().unidad(), hecha ? meta : van, meta, false,
			hecha ? "El lunes habrá misiones nuevas" : "Paga " + Semana.PAGA + " monedas",
			!hecha && t.ir() != null ? q -> this.irse(t.ir()) : q -> this.contestar(hecha ? "Esta misión ya está cobrada. El lunes habrá otra." : Semana.delServidor(i) ? "Aportad entre todos. La cobra quien participe." : t.pista() + ". Paga " + Semana.PAGA + " monedas.")
		);
	}

	/** Lo que se recoge cada día con Ivy: el regalo y el encargo. */
	private Renglon hoy(UUID id) {
		boolean regalo = Economia.pendiente(id), cobrado = Encargos.cobrado(id);
		Encargos.Encargo e = Encargos.hoy();
		int lleva = cobrado ? e.cuanto() : Encargos.llevo(this.jugador), racha = Economia.diaDeRacha(id) - (regalo ? 1 : 0);
		boolean listo = !cobrado && lleva >= e.cuanto();
		String encargo = e.que() + ": " + lleva;
		return new Renglon(
			"Hoy con Ivy", Items.CHEST, regalo ? "Recoge tu regalo en la plaza" : listo ? "Recoge " + Encargos.PAGA + " monedas en la plaza" : cobrado ? "Completado. Vuelve mañana" : encargo,
			de((regalo ? 0 : 1) + (cobrado ? 1 : 0), 2), (regalo ? 0 : 1) + (cobrado ? 1 : 0), 2, regalo || listo,
			"Regalo: " + (racha == 1 ? "un día seguido" : racha + " días seguidos") + ". Encargo: " + (cobrado ? "completado" : e.que() + ", " + de(lleva, e.cuanto()) + e.unidad()),
			regalo || listo ? q -> this.irse(MenuPerfil::aIvy) : q -> this.contestar(cobrado ? "Mañana habrá otro regalo y otro encargo." : e.que() + " en el mundo salvaje y recoge " + Encargos.PAGA + " monedas con Ivy.")
		);
	}

	private Renglon coleccion() {
		Map<String, Boolean> m = Coleccion.todas(this.jugador);
		int van = (int) m.values().stream().filter(x -> x).count();
		return new Renglon("Mi colección", Items.ARMOR_STAND, "Títulos, gorros, auras y más", de(van, m.size()), van, m.size(), false, "Todo lo que has ganado y comprado, y cómo conseguir lo que falta", q -> this.irse(MenuColeccion::abrir));
	}

	private Renglon deProgresos() {
		List<AdvancementHolder> l = logros();
		int van = this.hechos(l);
		return new Renglon("Progresos", Items.EXPERIENCE_BOTTLE, van == l.size() ? "Todos conseguidos" : "Te faltan " + (l.size() - van) + " por conseguir", de(van, l.size()), van, l.size(), false, "Los progresos de Minecraft y las monedas que paga cada uno", q -> this.ver(Vista.PROGRESOS, null));
	}

	private Renglon pagina(Pagina p) {
		List<AdvancementHolder> l = p.logros();
		int van = this.hechos(l), pagan = l.stream().filter(a -> !Logros.tiene(this.jugador, a)).mapToInt(MenuPerfil::paga).sum();
		return new Renglon(p.nombre, p.icono, van == l.size() ? "Completada" : "Quedan " + Texto.numero(pagan) + " monedas", de(van, l.size()), van, l.size(), false, "Haz clic para ver los que te faltan", q -> this.ver(Vista.PROGRESOS, p));
	}

	private List<Renglon> renglones() {
		if (this.vista != Vista.PROGRESOS) {
			return this.vista == Vista.INICIO ? this.principio() : this.deLaSemana();
		}
		List<Renglon> l = new ArrayList<>();
		for (Pagina p : Pagina.values()) {
			l.add(this.pagina(p));
		}
		return l;
	}

	private void ver(Vista vista, Pagina p) {
		this.vista = vista;
		this.pagina = p;
		this.hoja = 0;
		this.refrescar();
	}

	private static DisplayInfo ficha(AdvancementHolder a) {
		return a.value().display().orElseThrow();
	}

	private static int paga(AdvancementHolder a) {
		return Logros.monedas(ficha(a).type());
	}

	/** Los de la página abierta: primero, los que faltan. */
	private List<AdvancementHolder> ordenados() {
		List<AdvancementHolder> l = new ArrayList<>(this.pagina.logros());
		if (this.tactil) {
			// Leídos uno detrás de otro, solo interesan los que faltan.
			l.removeIf(a -> Logros.tiene(this.jugador, a));
		}
		l.sort((a, b) -> Boolean.compare(Logros.tiene(this.jugador, a), Logros.tiene(this.jugador, b)));
		return l;
	}

	private int caben() {
		return this.tactil ? 10 : CASILLAS;
	}

	private int hojas() {
		return Math.max(1, Math.ceilDiv(this.ordenados().size(), this.caben()));
	}

	// --- El dibujo --------------------------------------------------------------------------------------------

	private static int parte(int van, int todos) {
		return van == 0 ? 0 : van >= todos ? 20 : Math.clamp(van * 20 / todos, 1, 19);
	}

	private String nombre() {
		return this.pagina != null ? this.pagina.nombre : this.vista == Vista.PROGRESOS ? "Progresos" : this.vista == Vista.SEMANA ? "Misiones semanales" : "Mi perfil";
	}

	@Override
	protected Component titulo(String frase) {
		if (!PaqueteRecursos.tiene(this.jugador)) {
			return Texto.de("&0&l" + this.nombre());
		}
		if (this.vista == Vista.SEMANA) {
			String v = Semana.plan().vecino();
			return this.lineas(
				MenuMisiones.cabecera(this.jugador, 45, frase, 104, MenuMisiones.color(v)).append(COMUN.pieza(COMUN.datos.getAsJsonObject("bustos").get(v).getAsString()))
					.append(COMUN.escribir("mision_nombre", 8.6, 45, "Semana de " + Misiones.historia(v).corto, CLARO)).append(atras(151))
			);
		}
		int[] total = this.total();
		boolean progresos = this.vista == Vista.PROGRESOS;
		MutableComponent t = MenuMisiones.cabecera(this.jugador, progresos ? "progresos" : "perfil", this.nombre(), frase);
		if (frase.isEmpty()) {
			t.append(COMUN.escribir("mision_frase0", 6.6, Titulos.TEXTO, this.resumen(), MenuMisiones.SALUDO));
			for (int i = 0; i < 2; i++) {
				t.append(LAMINA.en(LAMINA.datos.getAsJsonArray("barra").get(parte(total[0], total[1])).getAsJsonArray().get(i).getAsString(), Titulos.TEXTO + 55 * i, 55, CLARO));
			}
		}
		if (progresos) {
			t.append(atras(151));
		}
		return this.pagina != null ? this.casillas(t) : this.lineas(t);
	}

	private Component lineas(MutableComponent t) {
		boolean semana = this.vista == Vista.SEMANA;
		t.append(LAMINA.pieza(LAMINA.datos.get(semana ? "semana" : this.vista == Vista.PROGRESOS ? "progresos" : "perfil").getAsString()));
		List<Renglon> filas = this.renglones();
		for (int i = 0; i < filas.size(); i++) {
			Renglon r = filas.get(i);
			if (this.vista == Vista.INICIO && i >= ENTEROS) { // Los dos últimos comparten línea.
				t.append(LAMINA.escribir("coleccion_detalle" + ENTEROS, 5.4, 28 + (i - ENTEROS) * MITAD, r.cuenta, r.van >= r.todos ? VERDE : ORO));
				continue;
			}
			if (semana) {
				t.append(LAMINA.escribir("coleccion_renglon" + i, 6.4, 28, r.nombre, CLARO));
			}
			t.append(LAMINA.escribir("coleccion_detalle" + i, 5.4, 28, MenuColeccion.recortar(r.detalle, 5.4, 90), r.color()))
				.append(LAMINA.escribir("coleccion_cuenta" + i, 5.8, 160 - LAMINA.ancho(r.cuenta, 5.8), r.cuenta, r.van >= r.todos ? VERDE : ORO))
				.append(LAMINA.en(LAMINA.datos.getAsJsonArray("barras").get(i).getAsJsonArray().get(parte(r.van, r.todos)).getAsString(), 124, 36, CLARO));
			if (r.aviso) {
				t.append(LAMINA.en(LAMINA.datos.getAsJsonArray("avisos").get(i).getAsString(), (int) Math.ceil(30 + LAMINA.ancho(r.nombre, 6.4)), 8, CLARO));
			}
		}
		return t;
	}

	private Component casillas(MutableComponent t) {
		List<AdvancementHolder> l = this.ordenados();
		for (int i = 0; i < CASILLAS && this.hoja * CASILLAS + i < l.size(); i++) {
			boolean suyo = Logros.tiene(this.jugador, l.get(this.hoja * CASILLAS + i));
			t.append(LAMINA.en(LAMINA.datos.getAsJsonArray("logros").get(i / 9).getAsJsonArray().get(suyo ? 1 : 0).getAsString(), 7 + i % 9 * 18, 18, CLARO));
		}
		boolean mas = this.hojas() > 1;
		return t.append(MenuMonedas.volver()).append(COMUN.pieza(COMUN.datos.getAsJsonObject("botones").get(mas ? "aceptar" : "dejar").getAsString()))
			.append(COMUN.centrar("mision_boton", 8, 116.2, this.abajo(), mas ? TINTA : SUAVE));
	}

	/** Lo que dice el botón de abajo de una página. */
	private String abajo() {
		int faltan = (int) this.pagina.logros().stream().filter(a -> !Logros.tiene(this.jugador, a)).count();
		return this.hojas() > 1 ? this.hoja + 1 < this.hojas() ? "Ver más" : "Ver los primeros" : faltan == 0 ? "Todos conseguidos" : faltan == 1 ? "Te falta uno" : "Te faltan " + faltan;
	}

	// --- Los botones --------------------------------------------------------------------------------------------

	private ItemStack objeto(AdvancementHolder a) {
		DisplayInfo f = ficha(a);
		boolean suyo = Logros.tiene(this.jugador, a), secreto = f.hidden() && !suyo;
		ItemStack i = secreto ? new ItemStack(Items.ENDER_CHEST) : f.icon().create();
		i.set(DataComponents.ITEM_NAME, Texto.de(suyo ? "&a✔ " : "&e").append(secreto ? Component.literal("Progreso secreto") : f.title()));
		List<Component> l = new ArrayList<>();
		l.add(Botonera.linea(suyo ? "&aConseguido" : "&f+" + paga(a) + " monedas"));
		l.add(secreto ? Botonera.linea("&7Descúbrelo jugando.") : Botonera.linea("&7").copy().append(f.description()));
		i.set(DataComponents.LORE, new ItemLore(l));
		i.set(DataComponents.ATTRIBUTE_MODIFIERS, ItemAttributeModifiers.EMPTY);
		return i;
	}

	@Override
	protected void rellenar() {
		if (this.vista != Vista.INICIO && this.pagina == null) {
			this.boton(this.dibujado ? 8 : 45, 1, 1, icono(Items.ARROW, "&fVolver"), x -> this.ver(Vista.INICIO, null), 151, 18.4, 18, 12);
		}
		if (this.pagina == null) {
			List<Renglon> l = this.renglones();
			for (int i = 0; i < l.size(); i++) {
				Renglon r = l.get(i);
				ItemStack icono = icono(r.icono, (r.aviso ? "&a&l" : "&e") + r.nombre, (r.van >= r.todos ? "&a" : "&f") + r.cuenta + " &8· " + (r.aviso ? "&a" : "&f") + r.detalle, "&7" + r.ayuda);
				if (this.dibujado && this.vista == Vista.INICIO && i >= ENTEROS) {
					boolean segunda = i > ENTEROS;
					int hueco = 9 + 9 * ENTEROS + (segunda ? 5 : 0);
					this.boton(hueco, segunda ? 4 : 5, 1, icono, r.accion, segunda ? 95 : 5, 107.2, segunda ? 76 : 88, 16.6);
					this.iconoDeLinea(hueco, icono);
					continue;
				}
				this.boton(this.dibujado ? 9 + 9 * i : 20 + i, this.dibujado ? 9 : 1, 1, icono, r.accion);
				this.iconoDeLinea(9 + 9 * i, icono);
			}
			return;
		}
		if (this.dibujado) {
			this.boton(8, 1, 1, icono(Items.ARROW, "&fVolver"), x -> this.ver(Vista.PROGRESOS, null), 151, 18.4, 18, 12);
		}
		List<AdvancementHolder> l = this.ordenados();
		int caben = this.caben();
		for (int i = 0; i < caben && this.hoja * caben + i < l.size(); i++) {
			this.getContainer().setItem(9 + i, this.objeto(l.get(this.hoja * caben + i)));
		}
		this.boton(45, 3, 1, icono(Items.ARROW, "&fVolver"), x -> this.ver(Vista.PROGRESOS, null));
		if (this.hojas() > 1) {
			this.boton(48, 6, 1, icono(Items.MAP, "&f&l" + this.abajo()), x -> {
				this.hoja = (this.hoja + 1) % this.hojas();
				this.refrescar();
			});
		}
	}

	@Override
	protected void decir(String frase) {
		if (!frase.isEmpty()) {
			this.jugador.sendSystemMessage(Texto.aviso("&f" + frase));
		}
	}
}
