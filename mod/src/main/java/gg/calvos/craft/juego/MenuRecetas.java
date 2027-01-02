package gg.calvos.craft.juego;

import com.google.gson.JsonObject;
import eu.pb4.polydex.api.v1.recipe.PolydexEntry;
import eu.pb4.polydex.api.v1.recipe.PolydexPage;
import eu.pb4.polydex.api.v1.recipe.PolydexPageUtils;
import gg.calvos.craft.PaqueteRecursos;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Deque;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Consumer;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/** La lista de objetos y la receta de cada uno: a la izquierda, la cuadrícula y lo que sale; a la derecha, lo que hace falta y cuánto se tiene. El dibujo sale de herramientas/generar_menu_recetas.py. */
final class MenuRecetas extends Compras {
	private static final Lamina LAMINA = new Lamina("menu_recetas.json", "recetas");
	private static final int POR_HOJA = 12, RENGLONES = 10, USOS = 27;
	/** El sitio de la lista de materiales y su centro. */
	private static final double MATERIALES = 113.5, PANEL = 137.5;
	private static final int ANCHO = 54, FALTA = 0xFF9C8C;

	/** Donde se escribe el nombre en una tarjeta de la lista, lo que cabe y cuánto miden sus letras. */
	private static final double NOMBRE = 26.6, CABE = 33.6, FICHA_X = 7.6;
	private static final double LETRA = 5.4, CHICA = 4.7;

	/** Lo que se está viendo: una lista por hojas, o las recetas de un objeto. */
	private static final class Vista {
		private final String nombre;
		private final List<CatalogoRecetas.Modelo> lista;
		private final Recetas.Objeto objeto;
		/** La que asoma en la cabecera, o null. */
		private final String foto;
		/** Si son los colores o las maderas de un modelo, cómo se llaman. */
		private final String cuantos;
		private int hoja;
		/** Con el modpack: de dónde sale esa lista, para encenderlo en el índice, o lo que se ha escrito en el buscador. */
		private String donde = "", busca = "";

		Vista(String nombre, List<CatalogoRecetas.Modelo> lista, Recetas.Objeto objeto, String foto, String cuantos) {
			this.nombre = nombre;
			this.lista = lista;
			this.objeto = objeto;
			this.foto = foto;
			this.cuantos = cuantos;
		}

		static Vista de(Recetas.Objeto o) {
			return new Vista(o.nombre(), List.of(), o, null, "");
		}

		static Vista de(String nombre, List<Recetas.Objeto> l, String foto) {
			List<CatalogoRecetas.Modelo> m = CatalogoRecetas.modelos(l);
			return m.size() == 1 ? de(m.getFirst(), foto) : new Vista(nombre, m, null, foto, "");
		}

		/** Con uno solo, su receta; si no, sus colores o sus maderas. */
		static Vista de(CatalogoRecetas.Modelo m, String foto) {
			return m.suyos().size() == 1 ? de(m.muestra()) : new Vista(m.nombre(), CatalogoRecetas.variantes(m), null, foto, m.cuantos());
		}
	}

	/** Por donde ha pasado, para volver paso a paso. */
	private final Deque<Vista> camino;
	private Recetas.Receta receta;
	private List<Recetas.Material> materiales = List.of();
	private int hojas;
	/** Lo que se fabrica con el objeto que se está viendo. */
	private List<Recetas.Objeto> usos = List.of();

	private MenuRecetas(int id, Inventory inventario, ServerPlayer j, Deque<Vista> camino) {
		super(id, inventario, j);
		this.camino = camino;
		this.colocar();
	}

	static void lista(ServerPlayer j, String nombre, List<Recetas.Objeto> l) {
		lista(j, nombre, l, null);
	}

	/** @param foto la que asoma en la cabecera, o null */
	static void lista(ServerPlayer j, String nombre, List<Recetas.Objeto> l, String foto) {
		abrir(j, Vista.de(nombre, l, foto));
	}

	static void ver(ServerPlayer j, Recetas.Objeto o) {
		abrir(j, Vista.de(o));
	}

	private static void abrir(ServerPlayer j, Vista v) {
		Deque<Vista> camino = new ArrayDeque<>(List.of(v));
		mostrar(j, new MenuRecetas(0, j.getInventory(), j, camino).saludo(), (id, inventario) -> new MenuRecetas(id, inventario, j, camino));
	}

	// --- Con el modpack ----------------------------------------------------------------------------------

	/** Lo que cabe en la tira de lo que se fabrica con un objeto: lo demás se ve como lista. */
	private static final int TIRA = 24;

	/** El índice, con esa lista abierta. @param cual como en Recetas.de */
	static void entera(ServerPlayer j, String cual) {
		abrir(j, indice(j, cual));
	}

	static void buscada(ServerPlayer j, String que) {
		abrir(j, hallados(j, que));
	}

	private static Vista indice(ServerPlayer j, String cual) {
		CatalogoRecetas.Apartado a = Recetas.apartado(cual);
		Recetas.Tema t = Recetas.tema(cual);
		if (a == null && t != null && !CatalogoRecetas.de(t).isEmpty()) {
			a = CatalogoRecetas.de(t).getFirst(); // De un tema con apartados se enseña el primero.
		}
		String donde = a == null ? cual : a.name();
		Vista v = new Vista(a != null ? a.nombre : t != null ? t.nombre : "Puedes fabricar", CatalogoRecetas.modelos(Recetas.de(j, donde)), null, null, "");
		v.donde = donde;
		return v;
	}

	private static Vista hallados(ServerPlayer j, String que) {
		Vista v = new Vista("«" + Escritura.limpio(que.strip()) + "»", CatalogoRecetas.modelos(Recetas.buscar(j, que)), null, null, "");
		v.busca = Escritura.limpio(que);
		return v;
	}

	@Override
	protected boolean enVentana() {
		return true;
	}

	/** La lista que se ve al lado de la receta. La de un objeto que no se ha elegido en ninguna es la de su apartado. */
	private Vista lista() {
		Vista v = this.camino.stream().filter(x -> x.objeto == null).findFirst().orElse(null);
		if (v == null) {
			Recetas.Objeto o = this.vista().objeto;
			CatalogoRecetas.Apartado a = CatalogoRecetas.de(o);
			v = indice(this.jugador, a != null ? a.name() : Recetas.tema(o.icono()).name());
			this.camino.addLast(v);
		}
		return v;
	}

	/** Otra lista: la receta que se ve pasa a ser la de su primer objeto. */
	private void poner(Vista lista) {
		this.camino.clear();
		this.abierta(lista);
	}

	/** Un objeto de la lista. No se vuelve por ellos uno a uno: «Volver» solo deshace los que se abren desde una receta. */
	private void elegir(Recetas.Objeto o) {
		while (this.vista().objeto != null) {
			this.camino.removeFirst();
		}
		this.abierta(Vista.de(o));
	}

	/** La receta de un material o una lista que se pide desde una receta: «Volver» lleva otra vez a ella. */
	private void abierta(Vista v) {
		this.camino.addFirst(v);
		this.leer();
		this.contestar(this.saludo());
	}

	private Runnable deshacer() {
		int lista = List.copyOf(this.camino).indexOf(this.lista());
		return lista < 2 && lista == this.camino.size() - 1 ? null : () -> {
			for (int k = lista < 2 ? lista + 1 : 1; k > 0; k--) {
				this.camino.removeFirst();
			}
			this.leer();
			this.contestar(this.saludo());
		};
	}

	/** Lo que se enseña del objeto que se mira. */
	private void leer() {
		Vista lista = this.lista();
		if (this.vista() == lista && !lista.lista.isEmpty()) {
			this.camino.addFirst(Vista.de(lista.lista.getFirst().muestra()));
		}
		Vista v = this.vista();
		List<Recetas.Receta> todas = v.objeto == null ? List.of() : Recetas.leer(this.jugador, v.objeto.entrada());
		this.hojas = todas.size();
		this.receta = todas.isEmpty() ? null : todas.get(Math.floorMod(v.hoja, todas.size()));
		this.materiales = this.receta == null ? List.of() : Recetas.materiales(this.jugador, this.receta);
		this.usos = v.objeto == null ? List.of() : usos(this.jugador, v.objeto.entrada());
	}

	/** El índice, el buscador, una lista y la receta de uno de sus objetos, todo a la vez (cliente/RecetasPropias.java). */
	@Override
	protected VentanaDeMenu ventana(String frase) {
		this.leer();
		Vista lista = this.lista(), v = this.vista();
		CatalogoRecetas.Apartado a = Recetas.apartado(lista.donde);
		Recetas.Tema t = a != null ? a.tema : Recetas.tema(lista.donde);
		List<Recetas.Tema> temas = Arrays.asList(Recetas.Tema.values());
		List<CatalogoRecetas.Apartado> suyos = t == null ? List.of() : CatalogoRecetas.de(t);
		VentanaDeMenu w = new VentanaDeMenu(this.jugador, "recetas", Recetas.FIGURA, Recetas.TITULO)
			.dato("temas", String.join("/", temas.stream().map(x -> x.nombre).toList())).dato("iconos", String.join("/", temas.stream().map(x -> x.icono).toList())).dato("tema", temas.indexOf(t))
			.dato("lista", lista.nombre).dato("cuantos", lista.lista.stream().mapToInt(m -> m.suyos().size()).sum()).dato("busca", lista.busca)
			.hace("tema", VentanaDeMenu.cada(temas.size(), k -> this.poner(indice(this.jugador, temas.get(k).name()))))
			.hace("ahora", () -> this.poner(indice(this.jugador, Recetas.AHORA)))
			.escribe("buscar", que -> this.poner(Ordenes.llana(que.strip()).isEmpty() ? indice(this.jugador, Recetas.PRIMERO) : hallados(this.jugador, que)));
		if (lista.donde.equals(Recetas.AHORA)) {
			w.dato("ahora", 1);
		}
		if (!suyos.isEmpty()) {
			w.dato("apartados", String.join("/", suyos.stream().map(x -> x.nombre).toList())).dato("apartado", suyos.indexOf(a)).hace("apartado", VentanaDeMenu.cada(suyos.size(), k -> this.poner(indice(this.jugador, suyos.get(k).name()))));
		}
		CatalogoRecetas.Modelo mio = null;
		for (int k = 0; k < lista.lista.size(); k++) {
			CatalogoRecetas.Modelo m = lista.lista.get(k);
			boolean este = v.objeto != null && m.suyos().stream().anyMatch(o -> o.entrada() == v.objeto.entrada());
			mio = este ? m : mio;
			w.cosa("l" + k, m.suyos().size() > 1 ? m.nombre() : m.muestra().nombre(), null, m.muestra().icono().copyWithCount(1), VentanaDeMenu.marcas("sec", "l", "varios", m.suyos().size() > 1 ? m.suyos().size() : null, "este", este ? 1 : null), List.of(() -> this.elegir(m.muestra())));
		}
		if (v.objeto == null) {
			return w.dato("dice", lista.busca.isEmpty() ? "Con lo que llevas encima no puedes fabricar nada." : "No hay ninguna receta con ese nombre.");
		}
		w.dato("objeto", v.objeto.nombre());
		if (mio != null && mio.suyos().size() > 1) {
			CatalogoRecetas.Modelo suyo = mio;
			w.dato("cuales", mio.cuantos()).hace("variantes", () -> this.abierta(new Vista(suyo.nombre(), CatalogoRecetas.variantes(suyo), null, null, "")));
			for (int k = 0; k < mio.suyos().size(); k++) {
				Recetas.Objeto o = mio.suyos().get(k);
				w.cosa("v" + k, o.nombre(), null, o.icono().copyWithCount(1), VentanaDeMenu.marcas("sec", "v", "este", o.entrada() == v.objeto.entrada() ? 1 : null), List.of(() -> this.elegir(o)));
			}
		}
		if (this.receta != null) {
			this.receta(w, v);
		}
		for (int k = 0; k < Math.min(TIRA, this.usos.size()); k++) {
			Recetas.Objeto o = this.usos.get(k);
			w.cosa("u" + k, o.nombre(), null, o.icono().copyWithCount(1), VentanaDeMenu.marca("sec", "u"), List.of(() -> this.abierta(Vista.de(o))));
		}
		return w.dato("usos", this.usos.size()).hace("usos", () -> this.abierta(new Vista("Con " + Recetas.enFrase(v.objeto.nombre()), CatalogoRecetas.modelos(this.usos), null, null, ""))).dato("dice", this.saludo());
	}

	private void receta(VentanaDeMenu w, Vista v) {
		w.dato("hoja", Math.floorMod(v.hoja, this.hojas) + 1).dato("hojas", this.hojas).dato("sitio", this.receta.sitio(this.jugador)).dato("notas", String.join(" · ", this.receta.notas()))
			.hace("hoja", () -> this.pasar(-1), () -> this.pasar(1));
		if (this.receta.mesa()) {
			w.dato("mesa", 1);
		}
		w.cosa("d", this.receta.sitio(this.jugador), null, new ItemStack(this.receta.donde().getItem()), VentanaDeMenu.marca("sec", "d"), List.of());
		List<List<Item>> clases = this.receta.casillas().stream().map(MenuRecetas::clase).distinct().toList();
		for (int k = 0; k < this.receta.casillas().size(); k++) {
			Recetas.Casilla c = this.receta.casillas().get(k);
			List<String> otros = c.valen().stream().filter(i -> !i.is(c.ver().getItem())).map(i -> Recetas.nombre(this.jugador, i)).distinct().toList();
			this.material(w, "g" + k, Recetas.nombre(this.jugador, c.ver()), c.ver(), v, "sec", "g", "c", c.columna(), "f", c.fila(), "basta", this.materiales.get(clases.indexOf(clase(c))).basta() ? 1 : null,
				"otros", otros.isEmpty() ? null : String.join(", ", otros.subList(0, Math.min(3, otros.size()))) + (otros.size() > 3 ? " y " + (otros.size() - 3) + " más" : ""));
		}
		for (int k = 0; k < this.materiales.size(); k++) {
			Recetas.Material m = this.materiales.get(k);
			this.material(w, "m" + k, m.nombre() + (m.otros() ? " o similar" : ""), m.ver().copyWithCount(1), v, "sec", "m", "pide", m.pide(), "tiene", m.tiene());
		}
		for (int k = 0; k < this.receta.salen().size(); k++) {
			ItemStack i = this.receta.salen().get(k);
			w.cosa("s" + k, Recetas.nombre(this.jugador, i), null, i, VentanaDeMenu.marca("sec", "s"), List.of());
		}
	}

	private static List<Item> clase(Recetas.Casilla c) {
		return c.valen().stream().map(ItemStack::getItem).toList();
	}

	/** Lo que se echa en una receta: si también se fabrica, un clic enseña la suya. */
	private void material(VentanaDeMenu w, String clave, String nombre, ItemStack que, Vista v, Object... marcas) {
		PolydexEntry suya = PolydexPageUtils.getItemEntryFor(que);
		boolean tiene = suya != null && suya != v.objeto.entrada() && suya.getVisiblePagesSize(this.jugador) > 0;
		w.cosa(clave, nombre, null, que, VentanaDeMenu.marcas(marcas) + (tiene ? ";" + VentanaDeMenu.marca("ir", 1) : ""), tiene ? List.of(() -> this.abierta(Vista.de(Recetas.objeto(this.jugador, suya)))) : List.of());
	}

	private void pasar(int cuanto) {
		this.vista().hoja += cuanto;
		this.leer();
		this.contestar(this.saludo());
	}

	private Vista vista() {
		return this.camino.getFirst();
	}

	private void ir(Vista v) {
		this.camino.addFirst(v);
		this.contestar(this.alColocar());
	}

	/** La frase depende de la receta, que se lee al colocar. */
	private String alColocar() {
		this.colocar();
		return this.saludo();
	}

	@Override
	protected Runnable atras() {
		if (this.propia) {
			return this.deshacer();
		}
		return this.camino.size() == 1 ? null : () -> {
			this.camino.removeFirst();
			this.contestar(this.alColocar());
		};
	}

	private void hoja(int cuanto) {
		Vista v = this.vista();
		v.hoja = Math.floorMod(v.hoja + cuanto, Math.max(1, this.hojas));
		this.contestar(this.alColocar());
	}

	/** Lo que se fabrica con ese objeto. */
	private static List<Recetas.Objeto> usos(ServerPlayer j, PolydexEntry e) {
		Set<PolydexPage> paginas = new HashSet<>(e.getVisibleIngredientPages(j));
		return paginas.isEmpty() ? List.of() : Recetas.objetos(j).stream().filter(o -> o.entrada() != e && o.entrada().getVisiblePages(j).stream().anyMatch(paginas::contains)).toList();
	}

	@Override
	protected String saludo() {
		Vista v = this.vista();
		if (v.objeto == null) {
			return v.cuantos.isEmpty() ? "Elige un objeto." : "Hay " + v.cuantos + ".";
		}
		if (this.receta == null) {
			return "Este objeto no se fabrica.";
		}
		long faltan = this.materiales.stream().filter(m -> !m.basta()).count();
		return faltan == 0 ? "Tienes los materiales necesarios." : faltan == 1 ? "Te falta un material." : "Te faltan " + faltan + " materiales.";
	}

	@Override
	protected void rellenar() {
		Vista v = this.vista();
		if (v.objeto == null) {
			this.lista(v);
		} else {
			this.receta(v);
		}
	}

	private void flechas(int izquierda, int derecha, double x1, double x2, double y) {
		if (this.hojas > 1) {
			this.boton(izquierda, 1, 1, icono(Items.ARROW, "&fAnterior"), j -> this.hoja(-1), x1, y, 14, 14);
			this.boton(derecha, 1, 1, icono(Items.ARROW, "&fSiguiente"), j -> this.hoja(1), x2, y, 14, 14);
		}
	}

	/** Los que se ven a la vez en la lista: con el panel entero, el doble. */
	private int porHoja() {
		return this.tactil ? 3 * POR_HOJA : this.entero() ? 2 * POR_HOJA : POR_HOJA;
	}

	private void lista(Vista v) {
		int caben = this.porHoja();
		this.hojas = Math.max(1, Math.ceilDiv(v.lista.size(), caben));
		int desde = v.hoja * caben;
		for (int i = 0; i < Math.min(caben, v.lista.size() - desde); i++) {
			CatalogoRecetas.Modelo m = v.lista.get(desde + i);
			int hueco = this.tactil ? 9 + i : 9 + i / 3 * 9 + i % 3 * 3;
			ItemStack icono = m.muestra().icono();
			if (this.tactil && m.suyos().size() > 1) {
				icono = icono.copy();
				icono.set(DataComponents.CUSTOM_NAME, linea("&f" + m.nombre()));
			}
			Consumer<ServerPlayer> accion = j -> this.ir(Vista.de(m, v.foto));
			if (this.dibujado) {
				boolean varios = m.suyos().size() > 1;
				String nombre = varios ? m.nombre() : m.muestra().nombre();
				this.boton(hueco, 3, 1, varios ? icono(Items.PAPER, "&f" + nombre, "&7" + m.cuantos()) : icono(Items.PAPER, "&f" + nombre), accion, FICHA_X + 54 * (i % 3), (i < 15 ? 35.6 : 49.6) + 18 * (i / 3), 52.8, 16.8);
				this.icono(hueco, icono);
			} else {
				this.muestra(hueco, icono, m.cuantos().isEmpty() ? List.of() : List.of("&7" + m.cuantos()), accion);
			}
		}
		int pie = this.pie();
		this.boton(pie, 3, 1, this.iconoSalir(), x -> this.salir());
		this.flechas(pie + 3, pie + 5, 62.4, 99.6, 198.3);
		this.boton(this.hojas > 1 ? pie + 6 : pie + 3, this.hojas > 1 ? 3 : 6, 1, icono(Items.SPYGLASS, "&f&lBuscar"), RecetasBedrock.usa(this.jugador) ? j -> RecetasBedrock.otra(j, "Escribe el nombre de un objeto.") : x -> this.irse(Recetas::abrir));
	}

	private void receta(Vista v) {
		PolydexEntry e = v.objeto.entrada();
		List<Recetas.Receta> todas = Recetas.leer(this.jugador, e);
		this.hojas = todas.size();
		this.receta = todas.isEmpty() ? null : todas.get(Math.min(v.hoja, todas.size() - 1));
		this.materiales = this.receta == null ? List.of() : Recetas.materiales(this.jugador, this.receta);
		if (this.tactil) {
			this.usos = usos(this.jugador, e);
			this.recetaEnLista(v, e);
			return;
		}
		// Con el panel entero, encima de la cuadrícula va cuál de las recetas es.
		int baja = this.entero() ? 1 : 0;
		if (this.receta != null) {
			for (Recetas.Casilla c : this.receta.casillas()) {
				List<String> notas = new ArrayList<>();
				List<String> otros = c.valen().stream().filter(i -> !i.is(c.ver().getItem())).map(i -> Recetas.nombre(this.jugador, i)).distinct().toList();
				if (!otros.isEmpty()) {
					notas.add("&7También sirve: &f" + String.join(", ", otros.subList(0, Math.min(3, otros.size()))) + (otros.size() > 3 ? " y " + (otros.size() - 3) + " más" : ""));
				}
				PolydexEntry suya = PolydexPageUtils.getItemEntryFor(c.ver());
				boolean tiene = suya != null && suya.getVisiblePagesSize(this.jugador) > 0;
				if (tiene) {
					notas.add("&eHaz clic para ver su receta");
				}
				this.muestra(9 * (1 + baja + c.fila()) + c.columna(), c.ver(), notas, j -> {
					if (tiene) {
						Recetas.Objeto o = Recetas.objeto(j, suya);
						this.ir(Vista.de(o));
					}
				});
			}
			List<ItemStack> salen = this.receta.salen();
			for (int i = 0; i < salen.size(); i++) {
				this.poner(9 * (baja + fila(i, salen.size())) + 4, salen.get(i).copy());
			}
			ItemStack donde = icono(Items.PAPER, "&f" + this.receta.sitio(this.jugador), this.receta.notas().stream().map(n -> "&7" + n).toArray(String[]::new));
			ItemStack mesa = new ItemStack(this.receta.donde().getItem());
			mesa.set(DataComponents.LORE, donde.get(DataComponents.LORE));
			this.poner(36 + 9 * baja, mesa);
			this.nota(37 + 9 * baja, 4, donde);
			String[] detalle = this.materiales.stream().map(m -> (m.basta() ? "&a" : "&c") + m.nombre() + ": &ftienes " + m.tiene() + " de " + m.pide()).toArray(String[]::new);
			for (int f = 1; f < 4; f++) {
				this.nota(9 * (f + baja) + 6, 3, icono(Items.PAPER, "&fMateriales", detalle));
			}
		}
		this.usos = usos(this.jugador, e);
		if (this.entero()) {
			this.flechas(9, 13, 9.5, 82.5, 36.6);
			for (int i = 0; i < Math.min(USOS, this.usos.size()); i++) {
				Recetas.Objeto o = this.usos.get(i);
				this.muestra(FICHA + i, o.icono(), List.of("&eHaz clic para ver su receta"), j -> this.ir(Vista.de(o)));
			}
		} else {
			this.flechas(42, 44, 0, 0, 0);
		}
		this.abajo(this::usosDe);
	}

	/** En Bedrock la receta se lee: qué sale, dónde se fabrica, qué hace falta y cómo se coloca. Son botones los materiales que también se fabrican. */
	private void recetaEnLista(Vista v, PolydexEntry e) {
		int n = 0;
		if (this.receta != null) {
			List<String> l = new ArrayList<>();
			l.add("&fSe fabrica en: &b" + this.receta.sitio(this.jugador));
			this.receta.notas().forEach(x -> l.add("&7" + x));
			List<String> salen = this.receta.salen().stream().map(i -> Recetas.nombre(this.jugador, i) + (i.getCount() > 1 ? " ×" + i.getCount() : "")).toList();
			l.add("&fObtienes: " + String.join(", ", salen));
			if (this.hojas > 1) {
				l.add("&7Receta " + (Math.min(v.hoja, this.hojas - 1) + 1) + " de " + this.hojas);
			}
			this.poner(n++, icono(Items.PAPER, "&e" + v.objeto.nombre(), l.toArray(String[]::new)));
			l.clear();
			for (int i = 0; i < this.materiales.size(); i++) {
				Recetas.Material m = this.materiales.get(i);
				l.add("&f" + (i + 1) + ". " + m.nombre() + (m.otros() ? " u otro parecido" : "") + ": " + (m.basta() ? "&a" : "&c") + "tienes " + m.tiene() + " de " + m.pide());
			}
			this.poner(n++, icono(Items.PAPER, "&eMateriales", l.toArray(String[]::new)));
			if (this.receta.mesa() && this.receta.casillas().size() > 1) {
				this.poner(n++, icono(Items.PAPER, "&eColócalos así", this.colocacion()));
			}
			for (Recetas.Material m : this.materiales) {
				PolydexEntry suya = PolydexPageUtils.getItemEntryFor(m.ver());
				if (suya != null && suya != e && suya.getVisiblePagesSize(this.jugador) > 0) {
					ItemStack i = m.ver().copyWithCount(1);
					i.remove(DataComponents.LORE);
					this.muestra(n++, i, List.of("&7Ver su receta"), j -> this.ir(Vista.de(Recetas.objeto(j, suya))));
				}
			}
			this.boton(n++, 1, 1, icono(Items.CRAFTING_TABLE, "&fVer la cuadrícula", "&7Cada material en su casilla"), j -> PolydexPageUtils.openRecipeListUi(j, e, () -> this.contestar(this.alColocar())));
		}
		if (!this.usos.isEmpty()) {
			List<Recetas.Objeto> l = this.usos;
			this.boton(n, 1, 1, icono(Items.BOOK, "&fVer sus usos", l.size() == 1 ? "&7Sirve para fabricar 1 objeto" : "&7Sirve para fabricar " + l.size() + " objetos"), j -> this.ir(Vista.de("Usos", l, null)));
		}
		this.flechas(51, 52, 0, 0, 0);
		this.boton(53, 1, 1, this.iconoSalir(), x -> this.salir());
	}

	/** La cuadrícula, con el número de cada material en su casilla: las cifras y los guiones miden lo mismo en la letra del juego. */
	private String[] colocacion() {
		List<List<Item>> clases = this.receta.casillas().stream().map(c -> c.valen().stream().map(ItemStack::getItem).toList()).distinct().toList();
		String[][] sitio = new String[3][3];
		for (String[] fila : sitio) {
			Arrays.fill(fila, "&8-");
		}
		this.receta.casillas().forEach(c -> sitio[c.fila()][c.columna()] = "&f" + (clases.indexOf(c.valen().stream().map(ItemStack::getItem).toList()) + 1));
		return Arrays.stream(sitio).map(f -> String.join("   ", f)).toArray(String[]::new);
	}

	/** La fila del cofre de cada cosa que sale. */
	private static int fila(int cual, int cuantas) {
		return cuantas == 1 ? 2 : cuantas == 2 ? 1 + cual * 2 : 1 + cual;
	}

	private Orden usosDe() {
		List<Recetas.Objeto> l = this.usos;
		if (this.entero() && l.size() <= USOS) {
			return new Orden("aceptar", "Buscar otro objeto", Items.SPYGLASS, () -> Recetas.abrir(this.jugador)); // Ya se ven todos.
		}
		return l.isEmpty() ? this.nada("Sin otros usos") : new Orden("aceptar", "Ver sus usos", Items.CRAFTING_TABLE, () -> this.ir(Vista.de("Usos", l, null)));
	}

	// --- El dibujo ---------------------------------------------------------------------------------------

	private static String arte(String clave) {
		return LAMINA.datos.get(clave).getAsString();
	}

	/** Lo que quepa de ese texto, con puntos suspensivos. */
	private static String corto(String t, double alto, double ancho) {
		if (LAMINA.ancho(t, alto) <= ancho) {
			return t;
		}
		while (!t.isEmpty() && LAMINA.ancho(t + "…", alto) > ancho) {
			t = t.substring(0, t.length() - 1);
		}
		return t.strip() + "…";
	}

	@Override
	protected String figura() {
		return Recetas.FIGURA;
	}

	private MutableComponent cabecera(String nombre, String frase, String foto) {
		MutableComponent t = MenuMisiones.cabecera(this.jugador, Titulos.TEXTO, frase, 132, Titulos.color(Recetas.FIGURA), foto == null ? Titulos.escena(Recetas.FIGURA) : null, false);
		if (foto != null) {
			t.append(LAMINA.pieza(LAMINA.datos.getAsJsonObject("fotos").get(foto).getAsString()));
		}
		t.append(Titulos.figura(Recetas.FIGURA));
		boolean grande = LAMINA.ancho(nombre, 13) <= (foto == null ? 132 : 92);
		return t.append(LAMINA.escribir(grande ? "recetas_nombre" : "recetas_nombre_chico", grande ? 13 : 9, Titulos.TEXTO, grande ? nombre : corto(nombre, 9, 132), CLARO));
	}

	@Override
	protected int tono() {
		return Titulos.color(Recetas.FIGURA);
	}

	@Override
	protected Component titulo(String frase) {
		Vista v = this.vista();
		if (!PaqueteRecursos.tiene(this.jugador)) {
			return Texto.de("&0&l" + v.nombre);
		}
		MutableComponent t = this.cabecera(v.nombre, frase, v.foto);
		if (v.objeto == null) {
			this.fichas(t, v);
			t.append(this.pieSalir()).append(this.hojas > 1 ? Pie.tercio(this.entero(), 2, Pie.ACEPTAR, "Buscar") : Pie.principal(this.entero(), Pie.ACEPTAR, "Buscar otro objeto"));
			if (this.hojas > 1) {
				t.append(LAMINA.pieza(arte("flechas_lista"))).append(LAMINA.centrar("recetas_hoja_lista", 6.4, 88, v.hoja + 1 + " de " + this.hojas, CLARO));
			}
			if (v.lista.size() - v.hoja * this.porHoja() <= 15) {
				this.ayuda(t, "Elige un objeto", "Verás sus materiales y dónde se fabrica");
			}
			t.append(Pie.rotulo(v.lista.size() == 1 ? "1 objeto" : v.lista.size() + " objetos", ""));
			return t;
		}
		t.append(LAMINA.pieza(arte("receta")));
		if (this.receta != null) {
			for (int i = 0; i < 9; i++) {
				t.append(LAMINA.pieza(LAMINA.datos.getAsJsonArray("casillas").get(i).getAsString()));
			}
			int salen = this.receta.salen().size();
			for (int i = 0; i < salen; i++) {
				t.append(LAMINA.pieza(LAMINA.datos.getAsJsonArray("salen").get(fila(i, salen) - 1).getAsString()));
			}
			t.append(LAMINA.escribir("recetas_donde", 6.4, 28, corto(this.receta.sitio(this.jugador), 6.4, 68), CLARO));
			this.materiales(t);
		}
		if (this.hojas > 1) {
			t.append(LAMINA.pieza(arte("flechas_receta")));
		}
		t.append(LAMINA.centrar("recetas_hoja_receta", 7, 53, this.hojas > 1 ? "Receta " + (v.hoja + 1) + " de " + this.hojas : "Receta", CLARO));
		t.append(Pie.rotulo("Se usa para fabricar", this.usos.isEmpty() ? "" : String.valueOf(this.usos.size())));
		if (this.usos.isEmpty()) {
			this.ayuda(t, "Sin otros usos", "No es material de ninguna receta");
		}
		for (int i = 0; i < Math.min(USOS, this.usos.size()); i++) {
			t.append(LAMINA.pieza(LAMINA.datos.getAsJsonArray("usos").get(i).getAsString()));
		}
		return t.append(this.pie(this.usosDe()));
	}

	/** Lo que se lee abajo cuando no hay nada que enseñar ahí. */
	private void ayuda(MutableComponent t, String que, String detalle) {
		t.append(Pie.ficha()).append(LAMINA.centrar("recetas_nada", 7.4, 88, que, CLARO)).append(LAMINA.centrar("recetas_nada0", 6.2, 88, detalle, SUAVE));
	}

	/** Una tarjeta por modelo: su nombre y, si cabe, cuántos colores o maderas tiene. */
	private void fichas(MutableComponent t, Vista v) {
		int desde = v.hoja * this.porHoja();
		for (int i = 0; i < Math.min(this.porHoja(), v.lista.size() - desde); i++) {
			CatalogoRecetas.Modelo m = v.lista.get(desde + i);
			int f = i / 3;
			double x = NOMBRE + 54 * (i % 3);
			t.append(LAMINA.pieza(LAMINA.datos.getAsJsonArray("fichas").get(i).getAsString()));
			List<String> l = LAMINA.partir(m.nombre(), LETRA, CABE);
			if (l.size() > 2 || l.stream().anyMatch(s -> LAMINA.ancho(s, LETRA) > CABE)) {
				l = LAMINA.partir(m.nombre(), CHICA, CABE);
				for (int k = 0; k < Math.min(2, l.size()); k++) {
					String linea = k == 1 ? String.join(" ", l.subList(1, l.size())) : l.getFirst();
					t.append(LAMINA.escribir("recetas_fichita" + f + "_" + (l.size() == 1 ? 1 : k * 2), CHICA, x, corto(linea, CHICA, CABE), CLARO));
				}
				continue;
			}
			if (l.size() == 1 && m.cuantos().isEmpty()) {
				t.append(LAMINA.escribir("recetas_ficha" + f + "_1", LETRA, x, corto(l.getFirst(), LETRA, CABE), CLARO));
				continue;
			}
			t.append(LAMINA.escribir("recetas_ficha" + f + "_0", LETRA, x, corto(l.getFirst(), LETRA, CABE), CLARO));
			t.append(LAMINA.escribir("recetas_ficha" + f + "_2", LETRA, x, corto(l.size() > 1 ? l.get(1) : m.cuantos(), LETRA, CABE), l.size() > 1 ? CLARO : ORO));
		}
	}

	private void materiales(MutableComponent t) {
		int caben = RENGLONES, y = 0;
		for (int i = 0; i < this.materiales.size() && y < caben; i++) {
			Recetas.Material m = this.materiales.get(i);
			int quedan = this.materiales.size() - i - 1;
			if (y == caben - 1 && quedan > 0) {
				t.append(LAMINA.escribir("recetas_renglon" + y, 5.8, MATERIALES, "y " + (quedan + 1) + " más", SUAVE));
				return;
			}
			List<String> l = LAMINA.partir(Math.min(m.tiene(), m.pide()) + "/" + m.pide() + " " + m.nombre() + (m.otros() ? " o similar" : ""), 5.8, ANCHO);
			int lineas = Math.max(1, Math.min(Math.min(2, l.size()), caben - y - quedan));
			if (l.size() > lineas) {
				List<String> cortas = new ArrayList<>(l.subList(0, lineas));
				cortas.set(lineas - 1, corto(String.join(" ", l.subList(lineas - 1, l.size())), 5.8, ANCHO));
				l = cortas;
			}
			t.append(LAMINA.pieza(LAMINA.datos.getAsJsonArray(m.basta() ? "si" : "no").get(y).getAsString()));
			for (String linea : l) {
				t.append(LAMINA.escribir("recetas_renglon" + y++, 5.8, MATERIALES, linea, m.basta() ? VERDE : CLARO));
			}
		}
	}
}
