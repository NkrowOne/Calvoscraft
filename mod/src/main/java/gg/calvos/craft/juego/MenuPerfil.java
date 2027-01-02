package gg.calvos.craft.juego;

import gg.calvos.craft.CalvosCraft;
import gg.calvos.craft.PaqueteRecursos;
import gg.calvos.craft.ciudad.Vecinos;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Consumer;
import net.minecraft.advancements.AdvancementHolder;
import net.minecraft.advancements.AdvancementType;
import net.minecraft.advancements.DisplayInfo;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.ItemAttributeModifiers;
import net.minecraft.world.item.component.ItemLore;

/**
 * Las misiones semanales y los progresos de Minecraft, con lo que falta y lo que pagan. Se abren desde {@link Perfil}, que toma de aquí cuánto lleva el jugador de cada cosa.
 * El dibujo sale de herramientas/generar_menu_coleccion.py.
 */
final class MenuPerfil extends Botonera {
	private static final Lamina LAMINA = MenuColeccion.LAMINA, COMUN = MenuMisiones.LAMINA;
	private static final int CLARO = 0xFFFFFF, SUAVE = 0xA5B4D4, VERDE = 0x7FE09A, ORO = 0xFFD66E, RETO = 0xE3A6FF;
	private static final String SECRETO = "Progreso secreto";
	/** Lo que cabe de una página de progresos sin los gráficos del servidor. */
	private static final int CASILLAS = 36;
	/** Lo que lleva de cada cosa, por el orden de {@link #principio}. */
	static final int MISIONES = 0, SEMANALES = 1, COLECCION = 2, PROGRESOS = 3;
	private static final String PREMIO = "Completa cuatro: ¤" + Semana.EXTRA + ", " + Semana.TIRADAS + " tiradas de la Calvomática y " + Semana.TRAGAPERRAS + " de tragaperras";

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
	record Renglon(String nombre, Item icono, String detalle, String cuenta, int van, int todos, boolean aviso, String ayuda, Consumer<ServerPlayer> accion) {
		int color() {
			return this.aviso || this.van >= this.todos ? VERDE : SUAVE;
		}
	}

	private enum Vista {
		SEMANA, PROGRESOS
	}

	/** Lo que se ve y, en los progresos, cuál de sus páginas está abierta. */
	private Vista vista;
	private Pagina pagina;
	private int hoja;
	/** El progreso de la ficha, o null si es el primero de los que se ven. */
	private Identifier elegido;

	private MenuPerfil(int id, Inventory inventario, ServerPlayer j, Vista vista) {
		super(id, inventario, j);
		this.vista = vista;
		this.pagina = this.abierta(null);
		this.colocar();
	}

	static Renglon renglon(ServerPlayer j, int cual) {
		return new MenuPerfil(0, j.getInventory(), j, Vista.PROGRESOS).principio().get(cual);
	}

	static void semana(ServerPlayer j) {
		abrir(j, Vista.SEMANA);
	}

	static void progresos(ServerPlayer j) {
		abrir(j, Vista.PROGRESOS);
	}

	private static void abrir(ServerPlayer j, Vista vista) {
		mostrar(j, new MenuPerfil(0, j.getInventory(), j, vista).arriba(), (id, inventario) -> new MenuPerfil(id, inventario, j, vista));
	}

	// --- Con el modpack, en sus ventanas (cliente/SemanaPropia.java y cliente/ProgresosPropios.java) ----------

	@Override
	protected boolean enVentana() {
		return true;
	}

	@Override
	protected VentanaDeMenu ventana(String frase) {
		return this.vista == Vista.SEMANA ? this.enSemana() : this.enProgresos();
	}

	private VentanaDeMenu enSemana() {
		UUID id = this.jugador.getUUID();
		Semana.Plan plan = Semana.plan();
		VentanaDeMenu v = new VentanaDeMenu(this.jugador, "semana", "vecinos", "Misiones semanales").dato("monedas", Parcelas.cuenta(id).monedas).dato("quien", plan.vecino()).dato("color", MenuMisiones.tinte(plan.vecino())).dato("habla", plan.frase())
			.dato("resumen", Semana.completa(id) ? "Semana completa. El lunes habrá misiones nuevas." : "Completa cuatro de las cinco y llévate la recompensa.").dato("quedan", quedan())
			.dato("van", Semana.hechas(id)).dato("bastan", Semana.BASTAN).dato("extra", Semana.EXTRA).dato("tiradas", Semana.TIRADAS).dato("tragaperras", Semana.TRAGAPERRAS);
		if (Semana.completa(id)) {
			v.dato("completa", "");
		}
		for (int i = 0; i < Semana.TAREAS; i++) {
			Semana.Tarea t = Semana.tarea(i);
			Renglon r = this.semanal(id, i);
			boolean hecha = Semana.hecha(id, i), va = !hecha && t.ir() != null;
			v.cosa("tarea" + i, r.nombre, hecha ? t.pista() : r.detalle, new ItemStack(r.icono), String.join(";", List.of(
				VentanaDeMenu.marca("de", Semana.delServidor(i) ? "todos" : Semana.enGrupo(i) ? "grupo" : "ti"), VentanaDeMenu.marca("lleva", r.cuenta), VentanaDeMenu.marca("lleno", r.todos == 0 ? 0 : (int) (100L * r.van / r.todos)),
				VentanaDeMenu.marca("paga", Semana.paga(i)), hecha ? "hecha" : va ? "va" : "espera"
			)), va ? List.of(() -> this.irse(t.ir())) : List.of());
		}
		return v;
	}

	private VentanaDeMenu enProgresos() {
		int[] total = this.total();
		VentanaDeMenu v = new VentanaDeMenu(this.jugador, "progresos", "progresos", "Progresos").dato("monedas", Parcelas.cuenta(this.jugador.getUUID()).monedas)
			.dato("resumen", "Cada progreso de Minecraft tiene su recompensa.").dato("van", total[0]).dato("todos", total[1]);
		for (Pagina p : Pagina.values()) {
			v.cosa("pagina" + p.ordinal(), p.nombre, null, new ItemStack(p.icono), "pestana", List.of());
			for (AdvancementHolder a : p.logros()) {
				boolean suyo = Logros.tiene(this.jugador, a), secreto = this.secreto(a);
				v.cosa(a.id().getPath(), secreto ? SECRETO : this.leer(ficha(a).title()), secreto ? "Descúbrelo jugando." : this.leer(ficha(a).description()), secreto ? new ItemStack(Items.ENDER_CHEST) : ficha(a).icon().create(), String.join(";", List.of(
					VentanaDeMenu.marca("pagina", p.ordinal()), VentanaDeMenu.marca("clase", ficha(a).type().getSerializedName()), VentanaDeMenu.marca("paga", paga(a)), suyo ? "suyo" : "falta"
				)), List.of());
			}
		}
		return v;
	}

	// --- En Bedrock, los progresos con el mismo reparto que una tienda ------------------------------------------

	@Override
	protected Aspecto aspecto(String frase) {
		if (!this.tactil || this.pagina == null) {
			return null;
		}
		ServerPlayer j = this.jugador;
		Aspecto l = Aspecto.taquilla(j, "progresos", "Progresos", frase);
		for (Pagina p : Pagina.values()) {
			l.pestana(p.nombre, p == this.pagina, () -> this.ver(Vista.PROGRESOS, p));
		}
		for (AdvancementHolder a : this.ordenados()) {
			DisplayInfo f = ficha(a);
			boolean suyo = Logros.tiene(j, a), secreto = this.secreto(a);
			String clase = f.type() == AdvancementType.CHALLENGE ? "&dReto &7· " : f.type() == AdvancementType.GOAL ? "&bObjetivo &7· " : "";
			l.articulo(suyo ? 't' : 'a', suyo ? "Hecho" : "+" + paga(a), secreto ? SECRETO : this.leer(f.title()), Formularios.imagen(j, secreto ? new ItemStack(Items.ENDER_CHEST) : f.icon().create()),
				List.of(linea(clase + (suyo ? "&aConseguido" : "&eRecompensa: ¤" + paga(a))), linea("&7" + (secreto ? "Descúbrelo jugando." : this.leer(f.description())))), List.of(), false);
		}
		return l;
	}

	// --- Qué se ve --------------------------------------------------------------------------------------------

	/** Cuánto lleva de los progresos que se ven. */
	private int[] total() {
		List<AdvancementHolder> l = this.pagina != null ? this.pagina.logros() : logros();
		return new int[] {this.hechos(l), l.size()};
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

	/** Lo que se lee en la cabecera: la de los progresos, en Java, ya dice cuánto lleva. */
	private String arriba() {
		return this.tactil || this.vista == Vista.SEMANA ? this.resumen() : "";
	}

	private void refrescar() {
		this.contestar(this.arriba());
	}

	private static String de(int van, int todos) {
		return van + " de " + todos;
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
		UUID id = this.jugador.getUUID();
		return List.of(this.misiones(id), this.semanales(id), this.coleccion(), this.deProgresos());
	}

	private Renglon misiones(UUID id) {
		int van = 0, todos = 0;
		for (String v : Misiones.vecinos()) {
			van += Misiones.hechos(id, v);
			todos += Misiones.historia(v).capitulos.size();
		}
		String activa = Misiones.activa(id);
		Misiones.Cometido semanal = Serie.toca(id);
		boolean lista = activa != null && Misiones.estado(this.jugador, activa) == Misiones.Estado.LISTA;
		String[] marcha = activa == null ? null : MenuMisiones.enMarcha(this.jugador);
		int quedan = Misiones.quedanHoy(id);
		String detalle = lista ? "Vuelve con " + Misiones.corto(activa) + " y cobra" : activa != null ? marcha[0] + (marcha[1].isEmpty() ? "" : ": " + marcha[1])
			: van == todos && semanal == null ? "Todas las historias completadas" : quedan == 0 ? "Mañana podrás continuar" : semanal != null ? "Historia semanal: capítulo " + (semanal.n() + 1) : quedan == 1 ? "Hoy te queda un capítulo" : "Hoy te quedan " + quedan + " capítulos";
		return new Renglon("Misiones", Items.WRITABLE_BOOK, detalle, de(van, todos), van, todos, lista, "Las historias de los vecinos: capítulos pendientes, recompensas y ubicación", q -> this.irse(MenuMisiones::libreta));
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
		int minimo = Semana.minimo();
		String pista = aporte > 0 ? "Has aportado " + Texto.numero(aporte) + (aporte < minimo ? " de " + minimo : "") : t.pista();
		return new Renglon(
			Semana.que(i), t.icono(), hecha ? "Cobrada: ¤" + Semana.paga(i) : pista, hecha ? "Hecha" : Texto.numero(van) + " de " + Texto.numero(meta) + t.cual().unidad(), hecha ? meta : van, meta, false,
			hecha ? "El lunes habrá misiones nuevas" : "Paga ¤" + Semana.paga(i),
			!hecha && t.ir() != null ? q -> this.irse(t.ir()) : q -> this.contestar(hecha ? "Esta misión ya está cobrada. El lunes habrá otra." : Semana.delServidor(i) ? "Aportad entre todos. Con " + minimo + " tuyos, cobras ¤" + Semana.paga(i) + "." : t.pista() + ". Paga ¤" + Semana.paga(i) + ".")
		);
	}

	private Renglon coleccion() {
		Map<String, Boolean> m = Coleccion.todas(this.jugador);
		int van = (int) m.values().stream().filter(x -> x).count();
		return new Renglon("Mi colección", Items.ARMOR_STAND, "Títulos, gorros, auras y más", de(van, m.size()), van, m.size(), false, "Tus premios y compras, y cómo conseguir los que faltan", q -> this.irse(MenuColeccion::abrir));
	}

	private Renglon deProgresos() {
		List<AdvancementHolder> l = logros();
		int van = this.hechos(l);
		return new Renglon("Progresos", Items.EXPERIENCE_BOTTLE, van == l.size() ? "Todos conseguidos" : "Te faltan " + (l.size() - van) + " por conseguir", de(van, l.size()), van, l.size(), false, "Los progresos de Minecraft y las monedas que paga cada uno", q -> this.ver(Vista.PROGRESOS, null));
	}

	private Renglon pagina(Pagina p) {
		List<AdvancementHolder> l = p.logros();
		int van = this.hechos(l), pagan = l.stream().filter(a -> !Logros.tiene(this.jugador, a)).mapToInt(MenuPerfil::paga).sum();
		return new Renglon(p.nombre, p.icono, van == l.size() ? "Completada" : "Quedan ¤" + Texto.numero(pagan), de(van, l.size()), van, l.size(), false, "Haz clic para ver los que te faltan", q -> this.ver(Vista.PROGRESOS, p));
	}

	private List<Renglon> renglones() {
		if (this.vista == Vista.SEMANA) {
			return this.deLaSemana();
		}
		List<Renglon> l = new ArrayList<>();
		for (Pagina p : Pagina.values()) {
			l.add(this.pagina(p));
		}
		return l;
	}

	private void ver(Vista vista, Pagina p) {
		this.vista = vista;
		this.pagina = this.abierta(p);
		this.pasar(0);
	}

	/** En Bedrock, las páginas son pestañas: siempre hay una abierta. */
	private Pagina abierta(Pagina p) {
		return p == null && this.tactil && this.vista == Vista.PROGRESOS ? Pagina.STORY : p;
	}

	private void pasar(int hoja) {
		this.hoja = hoja;
		this.elegido = null;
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
		l.sort((a, b) -> Boolean.compare(Logros.tiene(this.jugador, a), Logros.tiene(this.jugador, b)));
		return l;
	}

	/** Con el dibujo, las cinco filas de la lista; si no caben, repartidos: la última hoja no se queda casi vacía. */
	private int caben() {
		int casillas = this.entero() ? 45 : CASILLAS, todos = this.ordenados().size();
		return this.entero() && todos > casillas ? Math.ceilDiv(todos, Math.ceilDiv(todos, casillas)) : casillas;
	}

	private int hojas() {
		return Math.max(1, Math.ceilDiv(this.ordenados().size(), this.caben()));
	}

	private List<AdvancementHolder> visibles() {
		List<AdvancementHolder> l = this.ordenados();
		int desde = this.hoja * this.caben();
		return l.subList(Math.min(desde, l.size()), Math.min(l.size(), desde + this.caben()));
	}

	/** El de la ficha: el que se ha pulsado o el primero de los que se ven. */
	private AdvancementHolder elegido() {
		List<AdvancementHolder> l = this.visibles();
		return l.stream().filter(a -> a.id().equals(this.elegido)).findFirst().orElse(l.getFirst());
	}

	/** Uno de los que no se explican hasta que se consiguen. */
	private boolean secreto(AdvancementHolder a) {
		return ficha(a).hidden() && !Logros.tiene(this.jugador, a);
	}

	/** Los dibujos de los objetos de otros mods que llevan los progresos, para verlos en grande. */
	static List<String> ajenos() {
		return CalvosCraft.servidor() == null ? List.of() : logros().stream().map(a -> ficha(a).icon().create().get(DataComponents.ITEM_MODEL)).filter(m -> m != null && !m.getNamespace().equals("minecraft")).map(Identifier::toString).toList();
	}

	// --- El dibujo --------------------------------------------------------------------------------------------

	static int parte(int van, int todos) {
		return van == 0 ? 0 : van >= todos ? 20 : Math.clamp(van * 20 / todos, 1, 19);
	}

	private String nombre() {
		return this.pagina != null ? this.pagina.nombre : this.vista == Vista.PROGRESOS ? "Progresos" : "Misiones semanales";
	}

	@Override
	protected int tono() {
		return this.vista == Vista.SEMANA ? MenuMisiones.color(Semana.plan().vecino()) : Titulos.color("progresos");
	}

	@Override
	protected Component titulo(String frase) {
		if (!PaqueteRecursos.tiene(this.jugador)) {
			return Texto.de("&0&l" + this.nombre());
		}
		if (this.vista == Vista.SEMANA) {
			String v = Semana.plan().vecino();
			return this.lineas(
				MenuMisiones.cabecera(this.jugador, 45, frase, 104, MenuMisiones.color(v), Titulos.escena("vecinos"), true).append(COMUN.pieza(COMUN.datos.getAsJsonObject("bustos").get(v).getAsString()))
					.append(MenuMisiones.nombre(this.jugador, "Semana de " + Misiones.historia(v).corto))
			);
		}
		MutableComponent t = MenuMisiones.cabecera(this.jugador, "progresos", this.nombre(), !frase.isEmpty() ? frase : this.pagina != null ? "Primero, los que te faltan." : "Elige una página.");
		return this.pagina != null ? this.casillas(t) : this.lineas(t);
	}

	private Component lineas(MutableComponent t) {
		boolean semana = this.vista == Vista.SEMANA;
		t.append(LAMINA.pieza(LAMINA.datos.get(semana ? "semana" : "progresos").getAsString()));
		List<Renglon> filas = this.renglones();
		for (int i = 0; i < filas.size(); i++) {
			Renglon r = filas.get(i);
			if (semana) {
				t.append(LAMINA.escribir("coleccion_renglon" + i, 6.4, 28, r.nombre, CLARO));
			}
			t.append(LAMINA.escribir("coleccion_detalle" + i, 5.4, 28, LAMINA.recortar(r.detalle, 5.4, 90), r.color()))
				.append(LAMINA.escribir("coleccion_cuenta" + i, 5.8, 160 - LAMINA.ancho(r.cuenta, 5.8), r.cuenta, r.van >= r.todos ? VERDE : ORO))
				.append(LAMINA.en(LAMINA.datos.getAsJsonArray("barras").get(i).getAsJsonArray().get(parte(r.van, r.todos)).getAsString(), 124, 36, CLARO));
			if (r.aviso) {
				t.append(LAMINA.en(LAMINA.datos.getAsJsonArray("avisos").get(i).getAsString(), (int) Math.ceil(30 + LAMINA.ancho(r.nombre, 6.4)), 8, CLARO));
			}
		}
		if (semana) {
			UUID id = this.jugador.getUUID();
			int van = Semana.hechas(id), bastan = Semana.BASTAN, faltan = bastan - van;
			MenuColeccion.resumen(t, "Recompensa semanal", de(Math.min(van, bastan), bastan), faltan <= 0 ? "Semana completa" : faltan == 1 ? "Te falta una misión" : "Te faltan " + faltan + " misiones",
				faltan <= 0 ? "El lunes habrá misiones nuevas" : "Completa cuatro de las cinco. " + quedan(), Math.min(van, bastan), bastan, "¤" + Semana.EXTRA + " y " + (Semana.TIRADAS + Semana.TRAGAPERRAS) + " tiradas gratis", "");
		} else {
			int[] total = this.total();
			int pagan = logros().stream().filter(a -> !Logros.tiene(this.jugador, a)).mapToInt(MenuPerfil::paga).sum();
			MenuColeccion.resumen(t, "Tus progresos", total[0] * 100 / total[1] + " %", total[0] == total[1] ? "Todos conseguidos" : "Te faltan " + (total[1] - total[0]), "Cada progreso de Minecraft tiene su recompensa",
				total[0], total[1], pagan == 0 ? "" : "Por ganar: ¤" + Texto.numero(pagan), de(total[0], total[1]));
		}
		return t.append(this.pieSalir());
	}

	private Component casillas(MutableComponent t) {
		List<AdvancementHolder> l = this.visibles();
		AdvancementHolder este = this.elegido();
		for (int i = 0; i < l.size(); i++) {
			t.append(LAMINA.en(LAMINA.datos.getAsJsonArray("logros").get(i / 9).getAsJsonArray().get((Logros.tiene(this.jugador, l.get(i)) ? 2 : 0) + (l.get(i) == este ? 1 : 0)).getAsString(), 7 + i % 9 * 18, 18, CLARO));
		}
		boolean suyo = Logros.tiene(this.jugador, este), secreto = this.secreto(este);
		t.append(Pie.ficha()).append(Pie.tarima());
		MenuColeccion.explicar(t, secreto ? SECRETO : this.leer(ficha(este).title()), ficha(este).type() == AdvancementType.CHALLENGE ? RETO : CLARO, secreto ? "Descúbrelo jugando." : this.leer(ficha(este).description()),
			suyo ? "Conseguido" : "Recompensa: ¤" + paga(este), suyo);
		int[] total = this.total();
		t.append(Pie.rotulo(this.hojas() > 1 ? "Página " + (this.hoja + 1) + " de " + this.hojas() : this.abajo(), de(total[0], total[1])));
		t.append(this.pieSalir());
		return this.hojas() > 1 ? t.append(Pie.principal(this.entero(), Pie.ACEPTAR, this.abajo())) : t;
	}

	private String leer(Component c) {
		return Formularios.sinColor(Formularios.texto(this.jugador, c));
	}

	/** Lo que dice el botón de abajo de una página. */
	private String abajo() {
		int faltan = (int) this.pagina.logros().stream().filter(a -> !Logros.tiene(this.jugador, a)).count();
		return this.hojas() > 1 ? this.hoja + 1 < this.hojas() ? "Ver más" : "Ver los primeros" : faltan == 0 ? "Todos conseguidos" : faltan == 1 ? "Te falta uno" : "Te faltan " + faltan;
	}

	// --- Los botones --------------------------------------------------------------------------------------------

	private ItemStack objeto(AdvancementHolder a) {
		DisplayInfo f = ficha(a);
		boolean suyo = Logros.tiene(this.jugador, a), secreto = this.secreto(a);
		ItemStack i = secreto ? new ItemStack(Items.ENDER_CHEST) : f.icon().create();
		i.set(DataComponents.ITEM_NAME, Texto.de(suyo ? "&a✔ " : "&e").append(secreto ? Component.literal(SECRETO) : f.title()));
		List<Component> l = new ArrayList<>();
		l.add(Botonera.linea(suyo ? "&aConseguido" : "&f+¤" + paga(a)));
		l.add(secreto ? Botonera.linea("&7Descúbrelo jugando.") : Botonera.linea("&7").copy().append(f.description()));
		i.set(DataComponents.LORE, new ItemLore(l));
		i.set(DataComponents.ATTRIBUTE_MODIFIERS, ItemAttributeModifiers.EMPTY);
		return i;
	}

	@Override
	protected Runnable atras() {
		return this.pagina == null || this.tactil ? null : () -> this.ver(Vista.PROGRESOS, null);
	}

	@Override
	protected String alVolver() {
		return this.vista == Vista.SEMANA ? this.resumen() : "";
	}

	@Override
	protected void rellenar() {
		if (this.pagina == null) {
			this.boton(this.pie(), this.entero() ? 3 : 1, 1, this.iconoSalir(), x -> this.salir());
			List<Renglon> l = this.renglones();
			for (int i = 0; i < l.size(); i++) {
				Renglon r = l.get(i);
				ItemStack icono = icono(r.icono, (r.aviso ? "&a&l" : "&e") + r.nombre, (r.van >= r.todos ? "&a" : "&f") + r.cuenta + " &8· " + (r.aviso ? "&a" : "&f") + r.detalle, "&7" + r.ayuda);
				this.boton(this.dibujado ? 9 + 9 * i : 20 + i, this.dibujado ? 9 : 1, 1, icono, r.accion);
				this.iconoDeLinea(9 + 9 * i, icono);
			}
			return;
		}
		if (this.tactil) {
			return;
		}
		List<AdvancementHolder> l = this.visibles();
		for (int i = 0; i < l.size(); i++) {
			AdvancementHolder a = l.get(i);
			this.poner(9 + i, this.dibujado ? marcar(this.objeto(a), 9 + i, 7.5 + i % 9 * 18, 35.5 + i / 9 * 18, 17, 17) : this.objeto(a));
			if (this.dibujado) {
				this.acciones.put(9 + i, x -> {
					this.elegido = a.id();
					this.refrescar();
				});
			}
		}
		if (this.dibujado) {
			this.poner(Toldo.PEANA, this.callado(Vitrina.poner(this.objeto(this.elegido()))));
		}
		this.boton(this.pie(), 3, 1, this.iconoSalir(), x -> this.salir());
		if (this.hojas() > 1) {
			this.boton(this.pie() + 3, 6, 1, icono(Items.MAP, "&f&l" + this.abajo()), x -> {
				this.pasar((this.hoja + 1) % this.hojas());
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
