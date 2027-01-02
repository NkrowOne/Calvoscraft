package gg.calvos.craft.juego;

import gg.calvos.craft.Precio;
import gg.calvos.craft.ciudad.Fiera.Especie;
import gg.calvos.craft.ciudad.Vecinos;
import gg.calvos.craft.juego.Caprichos.Capricho;
import gg.calvos.craft.juego.Caprichos.Clase;
import gg.calvos.craft.juego.Recompensas.Premio;
import gg.calvos.craft.red.VestidorPayload;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.function.Supplier;
import java.util.stream.IntStream;
import java.util.stream.Stream;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Prediction;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.ItemLore;
import net.minecraft.world.item.enchantment.EnchantmentEffectComponents;
import net.minecraft.world.item.enchantment.EnchantmentHelper;

/**
 * Todo lo que un jugador puede ganar o comprar para lucirse, venga de donde venga, y qué se puede hacer con cada cosa. Lo enseña {@link MenuColeccion}.
 * No guarda nada: lo lee de donde ya estaba (la cuenta, el inventario, el baúl y las obras).
 */
final class Coleccion {
	private static final int CASCO = EquipmentSlot.HEAD.getIndex(Inventory.INVENTORY_SIZE);
	private static final int DORADO = 0xFFD66E;

	/** La pestaña de los de la noche de caza. Detrás va la del botín del Rey Creeper, la última de las estatuas. */
	static final String TROFEOS = "Trofeos";
	static final String RETIRADOS = "Ya no se venden";

	enum Estado { FALTA, TIENE, EN_USO }

	/**
	 * Lo que hace el botón de una pieza.
	 * @param precio lo que cuesta, o 0; @param hacer devuelve lo que se contesta; @param irse si cierra el menú para seguir en otro sitio. Sin ninguno de los dos, solo informa
	 */
	record Accion(String texto, int precio, String pregunta, Function<ServerPlayer, String> hacer, Consumer<ServerPlayer> irse) {
		static Accion nada(String texto) {
			return new Accion(texto, 0, null, null, null);
		}

		static Accion ir(String texto, Consumer<ServerPlayer> irse) {
			return new Accion(texto, 0, null, null, irse);
		}

		/** Pide un segundo clic y no se paga con monedas. */
		static Accion preguntar(String texto, String pregunta, Function<ServerPlayer, String> hacer) {
			return new Accion(texto, 0, pregunta, hacer, null);
		}

		static Accion hacer(String texto, Function<ServerPlayer, String> hacer) {
			return new Accion(texto, 0, null, hacer, null);
		}

		/** Se puede hacer al momento y deshacer igual de rápido. */
		boolean directa() {
			return this.hacer != null && this.precio == 0 && this.pregunta == null;
		}
	}

	/**
	 * @param clave la de su foto (herramientas/generar_menu_coleccion.py); los títulos no tienen
	 * @param letra su color para quien no ve el dibujo
	 * @param que cómo se consigue o para qué sirve; @param pie en qué punto está, en dos o tres palabras
	 */
	record Pieza(String clave, String nombre, int color, String letra, Item icono, String que, String pie, Estado estado, Accion accion) {
		boolean suya() {
			return this.estado != Estado.FALTA;
		}
	}

	/** Las que se ven a la vez. */
	record Grupo(String nombre, List<Pieza> piezas) {
	}

	private static final int CABEN = 16;

	/** La cuadrícula admite dieciséis: cada fiesta y cada obra añaden los suyos, y los que no caben pasan a otra pestaña. */
	private static Stream<Grupo> partir(String nombre, List<Pieza> l) {
		return IntStream.rangeClosed(0, (l.size() - 1) / CABEN).mapToObj(i -> new Grupo(i == 0 ? nombre : nombre + " " + (i + 1), l.subList(i * CABEN, Math.min(l.size(), (i + 1) * CABEN))));
	}

	/** @param icono para quien no ve el dibujo */
	enum Apartado {
		TITULOS("Títulos", "Sin título", Items.NAME_TAG), GORROS("Gorros", "Ninguno", Items.GOLDEN_HELMET), AURAS("Auras", "Ninguna", Items.NETHER_STAR),
		ENTRADAS("Entradas", "Clásica", Items.OAK_FENCE_GATE), ESTATUAS("Estatuas", "", Items.GOLD_BLOCK), OBJETOS("Objetos", "Instrumentos, juguetes y armas", Items.GOAT_HORN);

		final String nombre;
		/** Lo que se lee si no lleva nada. */
		final String nada;
		final Item icono;

		Apartado(String nombre, String nada, Item icono) {
			this.nombre = nombre;
			this.nada = nada;
			this.icono = icono;
		}

		/** Los que ve ese jugador. El cofre, para quien juega en Java sin el modpack, está dibujado con letras y no tiene los objetos: los enseña {@link Taller}. */
		static List<Apartado> de(ServerPlayer j) {
			return Formularios.usa(j) || VentanaColeccion.usa(j) ? List.of(values()) : List.of(TITULOS, GORROS, AURAS, ENTRADAS, ESTATUAS);
		}

		List<Grupo> grupos(ServerPlayer j) {
			return switch (this) {
				case TITULOS -> Stream.of(
					new Grupo("En venta", Clase.TITULO.lista.stream().filter(x -> !Caprichos.retirado(x)).map(x -> comprable(j, Clase.TITULO, x)).toList()),
					new Grupo("Por méritos", Stream.concat(Stream.of(rango(j), deLaCasa(j), currante(j), buenaPersona(j), campeon(j), unaYCarne(j)), Monumento.anunciadas().stream().map(m -> premio(j, m, Premio.TITULO))).toList()),
					new Grupo(RETIRADOS, Clase.TITULO.lista.stream().filter(x -> Caprichos.retirado(x) && Clase.TITULO.tiene(j.getUUID(), x)).map(x -> comprable(j, Clase.TITULO, x)).toList())
				).filter(g -> !g.piezas.isEmpty()).toList();
				// Tres pestañas: el menú de Java no enseña más a la vez.
				case GORROS -> Stream.concat(
					Stream.of(
						new Grupo("Calvomática", Premios.gorros().stream().map(p -> gorro(j, p)).toList()),
						new Grupo("Vecinos", Misiones.vecinos().stream().map(v -> regalo(j, v)).toList())
					),
					partir("Premios", Stream.of(
						Monumento.anunciadas().stream().flatMap(m -> Arrays.stream(Premio.values()).filter(p -> p.pieza(m) != null).map(p -> premio(j, m, p))),
						Stream.of(corona(j)), latas(j), Fiestas.premios(j.getUUID()).stream().map(f -> deFiesta(j, f))
					).flatMap(x -> x).toList())
				).toList();
				case AURAS -> Auras.FAMILIAS.entrySet().stream().map(f -> new Grupo(f.getKey(), f.getValue().stream().map(a -> aura(j, a)).toList())).toList();
				case ENTRADAS -> List.of(new Grupo("En venta", Clase.ENTRADA.lista.stream().map(x -> comprable(j, Clase.ENTRADA, x)).toList()));
				case ESTATUAS -> Stream.concat(
					Monumento.anunciadas().stream().map(m -> new Grupo(m.rotulo(), Arrays.stream(Premio.values()).map(p -> premio(j, m, p)).toList())),
					Stream.of(new Grupo(TROFEOS, Arrays.stream(Especie.values()).map(x -> trofeo(j, x)).toList()), new Grupo("Rey Creeper", Arrays.stream(Botin.Pieza.values()).map(x -> botin(j, x)).toList()))
				).toList();
				case OBJETOS -> Stream.concat(
					Arrays.stream(Feria.Clase.values()).map(k -> new Grupo(k.varios, porPrecio(Feria.TODOS.stream().filter(o -> o.clase() == k), Feria.Objeto::clave).map(o -> objeto(j, o)).toList())),
					Stream.of(new Grupo("Armas", porPrecio(Armas.TODAS.stream(), Armas.Arma::clave).map(a -> arma(j, a)).toList()), new Grupo("Escudos", porPrecio(Armas.ESCUDOS.stream(), Armas.Arma::clave).map(a -> arma(j, a)).toList()))
				).toList();
			};
		}
	}

	private Coleccion() {
	}

	/** De lo más barato a lo más caro y, al final, lo que no se vende. */
	private static <T> Stream<T> porPrecio(Stream<T> l, Function<T, String> clave) {
		return l.sorted(Comparator.comparingInt(x -> Bazar.precio(clave.apply(x)) == 0 ? Integer.MAX_VALUE : Bazar.precio(clave.apply(x))));
	}

	/** Lo que tiene de cada apartado de los que ve y el total sin repetir: lo de las estatuas está también en su sitio. */
	static Map<String, Boolean> todas(ServerPlayer j) {
		Map<String, Boolean> m = new HashMap<>();
		for (Apartado a : Apartado.de(j)) {
			a.grupos(j).forEach(g -> g.piezas.forEach(p -> m.put(p.clave, p.suya())));
		}
		return m;
	}

	// --- Títulos y entradas ---------------------------------------------------------------------------------

	static final String CLASICA = "arco";

	/** La entrada de serie. No se consigue: no cuenta en la colección. */
	static Pieza clasica(ServerPlayer j) {
		boolean puesta = Clase.ENTRADA.puesto(j.getUUID()) == null;
		return new Pieza(
			CLASICA, "Clásica", 0xE2C79A, "&f", Items.OAK_FENCE_GATE, "Arco de piedra clara con dos faroles. La tienen todas las parcelas.", puesta ? "En uso" : "De serie", puesta ? Estado.EN_USO : Estado.TIENE,
			puesta ? Accion.nada("En uso") : quitar(Clase.ENTRADA)
		);
	}

	private static Accion quitar(Clase c) {
		boolean entrada = c == Clase.ENTRADA;
		return Accion.hacer(entrada ? "Usar la clásica" : "Quitar el título", j -> {
			c.poner(j.getUUID(), null);
			return entrada ? "Has vuelto a la entrada clásica." : "Tu nombre se muestra sin título.";
		});
	}

	private static Accion alternar(Clase c, Capricho x, boolean puesto) {
		return puesto ? quitar(c) : Accion.hacer(c == Clase.ENTRADA ? "Usar esta entrada" : "Usar este título", j -> {
			c.poner(j.getUUID(), x);
			return puesto(j, c, x);
		});
	}

	private static String puesto(ServerPlayer j, Clase c, Capricho x) {
		return c == Clase.TITULO ? "Tu título es ahora «" + x.nombre() + "»."
			: Parcelas.de(j.getUUID()).isEmpty() ? "Elegida. La verás en tu primera parcela." : "Tus parcelas ya tienen la entrada " + x.nombre() + ".";
	}

	private static Pieza comprable(ServerPlayer j, Clase c, Capricho x) {
		UUID id = j.getUUID();
		boolean entrada = c == Clase.ENTRADA, puesto = x.equals(c.puesto(id)), suyo = c.tiene(id, x);
		Accion a = suyo ? alternar(c, x, puesto) : new Accion(Compras.rotulo("Comprar", x.precio()), x.precio(), Compras.quedaran(j, x.precio()), q -> c.comprar(id, x) ? puesto(q, c, x) : null, null);
		return new Pieza(
			entrada ? x.clave() : "titulo/" + x.clave(), x.nombre(), x.color(), "&f", entrada ? Items.OAK_FENCE_GATE : Items.NAME_TAG,
			entrada ? x.dice() + " Se ve en todas tus parcelas." : x.dice() != null ? x.dice() : "Ya no se vende, pero es tuyo para siempre.", puesto ? "En uso" : suyo ? "Comprado" : "¤" + Texto.numero(x.precio()),
			puesto ? Estado.EN_USO : suyo ? Estado.TIENE : Estado.FALTA, a
		);
	}

	/** El de su rango de vecino, uno solo que cambia al subir. */
	private static Pieza rango(ServerPlayer j) {
		UUID id = j.getUUID();
		Capricho suyo = Rango.titulo(id), x = suyo == null ? Rango.primero() : suyo;
		boolean puesto = suyo != null && suyo.equals(Clase.TITULO.puesto(id));
		return new Pieza(
			VestidorPayload.RANGO, x.nombre(), x.color(), "&b", Items.NAME_TAG, "El título de tu rango de vecino, sobre tu cabeza. Cambia al subir.",
			puesto ? "En uso" : suyo != null ? "Tu rango" : "Primer rango", puesto ? Estado.EN_USO : suyo != null ? Estado.TIENE : Estado.FALTA,
			suyo != null ? alternar(Clase.TITULO, x, puesto) : Accion.ir("Ver los rangos", Rango::abrir)
		);
	}

	/** El de quien completa su pasaporte. */
	private static Pieza deLaCasa(ServerPlayer j) {
		UUID id = j.getUUID();
		Capricho x = Recorrido.DE_LA_CASA;
		boolean suyo = Clase.TITULO.tiene(id, x), puesto = suyo && x.equals(Clase.TITULO.puesto(id));
		return new Pieza(
			"titulo/" + x.clave(), x.nombre(), x.color(), "&6", Items.NAME_TAG, "Completa los doce sellos de tu pasaporte.",
			puesto ? "En uso" : suyo ? "Conseguido" : Recorrido.van(id) + " de " + Recorrido.TODOS + " sellos", puesto ? Estado.EN_USO : suyo ? Estado.TIENE : Estado.FALTA,
			suyo ? alternar(Clase.TITULO, x, puesto) : Accion.ir("Ver el pasaporte", Recorrido::abrir)
		);
	}

	/** El de quien completa cuatro semanas de misiones. */
	private static Pieza currante(ServerPlayer j) {
		UUID id = j.getUUID();
		Capricho x = Semana.CURRANTE;
		boolean suyo = Clase.TITULO.tiene(id, x), puesto = suyo && x.equals(Clase.TITULO.puesto(id));
		return new Pieza(
			"titulo/" + x.clave(), x.nombre(), x.color(), "&a", Items.NAME_TAG, "Completa las misiones semanales de cuatro semanas.",
			puesto ? "En uso" : suyo ? "Conseguido" : Parcelas.cuenta(id).semanas + " de " + Semana.PARA_TITULO + " semanas", puesto ? Estado.EN_USO : suyo ? Estado.TIENE : Estado.FALTA,
			suyo ? alternar(Clase.TITULO, x, puesto) : Accion.ir("Ver las misiones", MenuPerfil::semana)
		);
	}

	/** El de quien completa la historia semanal. */
	private static Pieza buenaPersona(ServerPlayer j) {
		UUID id = j.getUUID();
		Capricho x = Serie.TITULO;
		boolean suyo = Clase.TITULO.tiene(id, x), puesto = suyo && x.equals(Clase.TITULO.puesto(id));
		return new Pieza(
			"titulo/" + x.clave(), x.nombre(), x.color(), "&d", Items.NAME_TAG, "Completa los " + Serie.total() + " capítulos de la historia semanal.",
			puesto ? "En uso" : suyo ? "Conseguido" : Serie.hechos(id) + " de " + Serie.total() + " capítulos", puesto ? Estado.EN_USO : suyo ? Estado.TIENE : Estado.FALTA,
			suyo ? alternar(Clase.TITULO, x, puesto) : Accion.ir("Ver las misiones", MenuMisiones::libreta)
		);
	}

	/** El de los Juegos del Calvo dura una semana. */
	private static Pieza campeon(ServerPlayer j) {
		UUID id = j.getUUID();
		Capricho x = Marcador.MAQUINA;
		boolean suyo = id.equals(Marcador.campeon()), puesto = suyo && x.equals(Clase.TITULO.puesto(id));
		return new Pieza(
			"titulo/" + x.clave(), x.nombre(), x.color(), "&d", Items.NAME_TAG, "Para quien gana la semana en los Juegos del Calvo. Dura hasta el lunes siguiente.",
			puesto ? "En uso" : suyo ? "Hasta el lunes" : "Campeón semanal", puesto ? Estado.EN_USO : suyo ? Estado.TIENE : Estado.FALTA,
			suyo ? alternar(Clase.TITULO, x, puesto) : Accion.ir("Ver los juegos", MenuJuegos::abrir)
		);
	}

	/** El de quien trae a un amigo, y el de ese amigo. */
	private static Pieza unaYCarne(ServerPlayer j) {
		Capricho x = Invitados.UNA_Y_CARNE;
		boolean suyo = Clase.TITULO.tiene(j.getUUID(), x), puesto = suyo && x.equals(Clase.TITULO.puesto(j.getUUID()));
		return new Pieza(
			"titulo/" + x.clave(), x.nombre(), x.color(), "&c", Items.NAME_TAG, "Trae a un amigo. Cuando juegue " + Invitados.HORAS + " horas, lo ganáis los dos.",
			puesto ? "En uso" : suyo ? "Conseguido" : "Con un amigo", puesto ? Estado.EN_USO : suyo ? Estado.TIENE : Estado.FALTA,
			suyo ? alternar(Clase.TITULO, x, puesto) : Accion.ir("Traer a un amigo", Invitados::abrir)
		);
	}

	// --- Auras ----------------------------------------------------------------------------------------------

	private static Accion calvomatica() {
		return Accion.ir("Ir a la Calvomática", j -> Calvomatica.ir(j, Premios.Capsula.CLASICA));
	}

	/** Si ya tiene ese adorno: puesto, en el inventario o en el baúl. */
	static boolean repetido(ServerPlayer j, Premios.Premio p) {
		if (p.arma() != null) {
			return Armas.tiene(j.getUUID(), p.arma());
		}
		if (p.feria() != null) {
			return Feria.tiene(j.getUUID(), p.feria());
		}
		return p.aura() != null ? Parcelas.cuenta(j.getUUID()).auras.contains(p.aura().clave()) : Premios.esGorro(p) && (suyo(j, p) || donde(j, es(p.nombre())) != Sitio.NINGUNO);
	}

	/** Con vales suficientes, elegirlo; si no, el camino a la máquina. */
	private static Accion conseguir(ServerPlayer j, Premios.Rareza r, String nombre, Consumer<ServerPlayer> dar) {
		int cuesta = r.canje();
		if (Parcelas.cuenta(j.getUUID()).vales < cuesta) {
			return calvomatica();
		}
		return Accion.preguntar(Precio.boton("Canjear", cuesta + " vales"), "¿Canjear " + cuesta + " vales por «" + nombre + "»?", q -> {
			if (Parcelas.cuenta(q.getUUID()).vales < cuesta) {
				return null;
			}
			Parcelas.cambiar(q.getUUID(), z -> z.vales -= cuesta);
			dar.accept(q);
			return "Has conseguido «" + nombre + "».";
		});
	}

	private static String faltan(ServerPlayer j, Premios.Rareza r) {
		return Math.min(r.canje(), Parcelas.cuenta(j.getUUID()).vales) + " de " + r.canje() + " vales";
	}

	private static String llevas(Premios.Aura a) {
		return "Llevas puesta el aura «" + a.nombre() + "». También la ven los demás.";
	}

	private static Pieza aura(ServerPlayer j, Premios.Aura a) {
		Parcelas.Cuenta c = Parcelas.cuenta(j.getUUID());
		boolean suya = c.auras.contains(a.clave()), puesta = suya && a.clave().equals(c.aura), deRango = a == Rango.AURA, seVende = a.precio() > 0;
		Accion x = puesta ? Accion.hacer("Quitar el aura", q -> {
			Parcelas.cambiar(q.getUUID(), z -> z.aura = null);
			return "Ya no llevas ningún aura.";
		}) : suya ? Accion.hacer("Usar esta aura", q -> {
			Parcelas.cambiar(q.getUUID(), z -> z.aura = a.clave());
			return llevas(a);
		}) : deRango ? Accion.ir("Ver los rangos", Rango::abrir) : seVende ? new Accion(Compras.rotulo("Comprar", a.precio()), a.precio(), Compras.quedaran(j, a.precio()), q -> Auras.comprar(q.getUUID(), a) ? llevas(a) : null, null)
			: conseguir(j, a.rareza(), a.nombre(), q -> Parcelas.cambiar(q.getUUID(), z -> {
				z.auras.add(a.clave());
				z.aura = a.clave();
			}));
		return new Pieza(
			a.clave(), a.nombre(), a.color(), a.rareza().color, Items.NETHER_STAR, a.que() + (suya || seVende ? "" : deRango ? " Se consigue con el último rango de vecino." : " Se consigue en la Calvomática."),
			puesta ? "En uso" : suya ? seVende ? "Comprada" : "Conseguida" : deRango ? "Último rango" : seVende ? "¤" + Texto.numero(a.precio()) : faltan(j, a.rareza()), puesta ? Estado.EN_USO : suya ? Estado.TIENE : Estado.FALTA, x
		);
	}

	// --- Lo que se lleva en la cabeza -------------------------------------------------------------------------

	enum Sitio { CABEZA, ENCIMA, BAUL, EXPUESTO, NINGUNO }

	/** Los gorros son objetos: se reconocen por su nombre de serie, que un yunque no cambia. */
	static Predicate<ItemStack> es(String nombre) {
		return i -> {
			Component n = i.get(DataComponents.ITEM_NAME);
			return n != null && i.has(DataComponents.EQUIPPABLE) && !Muestrario.es(i) && n.getString().equals(nombre);
		};
	}

	/** Si se lo ha puesto alguna vez: desde entonces es suyo y se le da otro si lo pierde. */
	private static boolean suyo(ServerPlayer j, Premios.Premio p) {
		return Parcelas.cuenta(j.getUUID()).gorros.contains(modelo(p));
	}

	private static String modelo(Premios.Premio p) {
		return p.icono().get().get(DataComponents.ITEM_MODEL).getPath();
	}

	/** Lo que lleva en la cabeza, si aún no tiene dueño: un gorro de la Calvomática es de quien se lo pone, y un regalo, de quien lo ganó. Hasta entonces se puede vender. */
	static void vincular(ServerPlayer j, ItemStack i) {
		if (Recompensas.dueno(i) != null) {
			return;
		}
		Premios.Premio p = Premios.gorros().stream().filter(x -> es(x.nombre()).test(i)).findFirst().orElse(null);
		if (p == null) {
			if (Misiones.vecinos().stream().anyMatch(v -> es(Misiones.historia(v).premio).test(i) && Misiones.terminada(j.getUUID(), v)) || es(Corona.NOMBRE).test(i) && Marcador.corona(j.getUUID())) {
				Recompensas.marcar(j, i);
			}
			return;
		}
		if (suyo(j, p)) {
			return; // Otro igual: puede venderlo.
		}
		aSuNombre(j, i);
		Parcelas.cambiar(j.getUUID(), c -> c.gorros.add(modelo(p)));
		j.sendSystemMessage(Texto.aviso("&f«" + p.nombre() + "» ya es solo tuyo. Si lo pierdes, recupéralo gratis en tu colección. ").append(Texto.boton("&e[Ver mis gorros]", "/perfil gorros", "&7Todos los que tienes")));
	}

	private static ItemStack aSuNombre(ServerPlayer j, ItemStack i) {
		Recompensas.marcar(j, i);
		List<Component> l = new ArrayList<>(i.getOrDefault(DataComponents.LORE, ItemLore.EMPTY).lines());
		l.add(Botonera.linea("&7De &f" + j.getGameProfile().name()));
		i.set(DataComponents.LORE, new ItemLore(l));
		return i;
	}

	/** Mientras construye, su inventario es el que tiene guardado. */
	static Sitio donde(ServerPlayer j, Predicate<ItemStack> es) {
		Map<Integer, ItemStack> lleva = Obra.lleva(j);
		return es.test(lleva.getOrDefault(CASCO, ItemStack.EMPTY)) ? Sitio.CABEZA : lleva.values().stream().anyMatch(es) ? Sitio.ENCIMA : Baul.hay(j, es) ? Sitio.BAUL : Expositor.cual(j.getUUID(), es) != null ? Sitio.EXPUESTO : Sitio.NINGUNO;
	}

	/** @param nuevo de dónde sale si no lo tiene, o null si no se puede sacar otro */
	private static Accion ponerse(ServerPlayer j, Predicate<ItemStack> es, Sitio sitio, Supplier<ItemStack> nuevo) {
		if (sitio == Sitio.EXPUESTO) {
			return Accion.hacer("Recogerlo", q -> Expositor.recoger(q, Expositor.cual(q.getUUID(), es)));
		}
		if (Obra.activa(j)) {
			return Accion.nada("Sal del modo creativo");
		}
		if (sitio == Sitio.CABEZA) {
			return Accion.hacer("Quitármelo", Coleccion::quitar);
		}
		if (sitio == Sitio.BAUL && !Proteccion.ciudad(j)) {
			return Accion.nada("Está en tu baúl");
		}
		return Accion.hacer("Ponérmelo", q -> poner(q, es, nuevo));
	}

	private static boolean pegado(ItemStack i) {
		return EnchantmentHelper.has(i, EnchantmentEffectComponents.PREVENT_ARMOR_CHANGE);
	}

	private static String quitar(ServerPlayer j) {
		ItemStack i = j.getItemBySlot(EquipmentSlot.HEAD);
		if (Obra.activa(j) || i.isEmpty() || pegado(i)) {
			return null;
		}
		if (j.getInventory().getFreeSlot() < 0) {
			return Compras.LLENO + " Deja un hueco libre para guardarlo.";
		}
		j.setItemSlot(EquipmentSlot.HEAD, ItemStack.EMPTY);
		j.getInventory().placeItemBackInInventory(i, Prediction.SERVER_ONLY);
		return "Lo tienes en tu inventario.";
	}

	/** Lo saca del inventario o del baúl y se lo pone. Lo que llevaba en la cabeza pasa al inventario; si no cabe, no se mueve nada. */
	private static String poner(ServerPlayer j, Predicate<ItemStack> es, Supplier<ItemStack> nuevo) {
		if (Obra.activa(j)) {
			return null;
		}
		ItemStack antes = j.getItemBySlot(EquipmentSlot.HEAD);
		if (pegado(antes)) {
			return "El objeto de tu cabeza tiene la maldición de ligamiento.";
		}
		Inventory lleva = j.getInventory();
		int hueco = -1;
		for (int i = 0; i < lleva.getContainerSize() && hueco < 0; i++) {
			hueco = i != CASCO && es.test(lleva.getItem(i)) ? i : -1;
		}
		boolean libera = hueco >= 0 && hueco < Inventory.INVENTORY_SIZE && lleva.getItem(hueco).getCount() == 1;
		if (!antes.isEmpty() && !libera && lleva.getFreeSlot() < 0) {
			return Compras.LLENO + " Deja un hueco libre para el objeto que llevas en la cabeza.";
		}
		ItemStack gorro = hueco >= 0 ? lleva.getItem(hueco).split(1) : Proteccion.ciudad(j) ? Baul.sacar(j, es) : ItemStack.EMPTY;
		if (gorro.isEmpty() && nuevo != null && !Baul.hay(j, es) && Expositor.cual(j.getUUID(), es) == null) {
			gorro = nuevo.get();
		}
		if (gorro.isEmpty()) {
			return null;
		}
		j.setItemSlot(EquipmentSlot.HEAD, gorro);
		// Al guardarlo, lo de antes se queda vacío.
		boolean cambia = !antes.isEmpty();
		if (cambia) {
			lleva.placeItemBackInInventory(antes, Prediction.SERVER_ONLY);
		}
		return cambia ? "Gorro equipado. El objeto anterior está en tu inventario." : "Ya lo llevas puesto.";
	}

	private static String pie(Sitio s) {
		return switch (s) {
			case CABEZA -> "Lo llevas puesto";
			case ENCIMA -> "En tu inventario";
			case BAUL -> "En tu baúl";
			case EXPUESTO -> "Expuesto en tu parcela";
			case NINGUNO -> "";
		};
	}

	private static Estado estado(Sitio s) {
		return s == Sitio.CABEZA ? Estado.EN_USO : s == Sitio.NINGUNO ? Estado.FALTA : Estado.TIENE;
	}

	private static Pieza gorro(ServerPlayer j, Premios.Premio p) {
		ItemStack i = p.icono().get();
		Predicate<ItemStack> es = es(p.nombre());
		Sitio s = donde(j, es);
		boolean falta = s == Sitio.NINGUNO;
		if (falta && suyo(j, p)) {
			return new Pieza(
				i.get(DataComponents.ITEM_MODEL).getPath(), p.nombre(), p.rareza().tinte, p.rareza().color, Items.LEATHER_HELMET,
				"Es solo tuyo y no lo llevas encima. Póntelo y tendrás otro igual.", "Conseguido", Estado.TIENE, ponerse(j, es, s, () -> aSuNombre(j, p.icono().get()))
			);
		}
		return new Pieza(
			i.get(DataComponents.ITEM_MODEL).getPath(), p.nombre(), p.rareza().tinte, p.rareza().color, Items.LEATHER_HELMET,
			falta ? "Se consigue en la Calvomática. Es decorativo: no protege." : "Premio de la Calvomática. Es decorativo: no protege.",
			falta ? faltan(j, p.rareza()) : pie(s), estado(s), falta ? conseguir(j, p.rareza(), p.nombre(), q -> {
				Baul.entregar(q, p.icono().get());
				Mercado.asentar(q);
			}) : ponerse(j, es, s, null)
		);
	}

	private static Pieza regalo(ServerPlayer j, String v) {
		String nombre = Misiones.historia(v).premio, vecino = Vecinos.nombre(v);
		Predicate<ItemStack> es = es(nombre);
		Sitio s = donde(j, es);
		boolean ganado = Misiones.terminada(j.getUUID(), v), falta = s == Sitio.NINGUNO;
		return new Pieza(
			"vecinos/" + v, nombre, DORADO, "&e", Items.LEATHER_HELMET,
			!falta ? "Regalo de " + vecino + ". Es decorativo: no protege." : ganado ? "Regalo de " + vecino + ". No lo llevas encima. Póntelo y tendrás otro igual." : "Regalo de " + vecino + " por completar su historia.",
			!falta ? pie(s) : ganado ? "Conseguido" : Misiones.hechos(j.getUUID(), v) + " de " + Misiones.historia(v).capitulos.size() + " capítulos",
			falta && ganado ? Estado.TIENE : estado(s), !falta || ganado ? ponerse(j, es, s, () -> Misiones.premio(j, v)) : Accion.ir("Ver sus misiones", MenuMisiones::libreta)
		);
	}

	private static Pieza corona(ServerPlayer j) {
		Predicate<ItemStack> es = es(Corona.NOMBRE);
		Sitio s = donde(j, es);
		boolean ganado = Marcador.corona(j.getUUID()), falta = s == Sitio.NINGUNO;
		return new Pieza(
			Corona.CLAVE, Corona.NOMBRE, DORADO, "&e", Items.GOLDEN_HELMET,
			!falta ? "Se la quitaste al Rey Creeper. Es decorativa: no protege." : ganado ? "Se la quitaste al Rey Creeper. No la llevas encima. Póntela y tendrás otra igual." : "Para quien derrota al Rey Creeper en el asalto del sábado.",
			!falta ? pie(s) : ganado ? "Conseguida" : "Rey Creeper", falta && ganado ? Estado.TIENE : estado(s),
			!falta || ganado ? ponerse(j, es, s, () -> Corona.objeto(j)) : Accion.ir("Ver los juegos", MenuJuegos::abrir)
		);
	}

	/** El azul solo lo puede ganar quien llega con un amigo: los demás no lo ven. */
	private static Stream<Pieza> latas(ServerPlayer j) {
		UUID id = j.getUUID();
		return Arrays.stream(Invitados.Lata.values()).filter(l -> l == Invitados.Lata.NARANJA || l.ganada(id) || Invitados.recien(id)).map(l -> personal(
			j, l.modelo(), l.nombre, l.color, l.ganada(id), l == Invitados.Lata.NARANJA ? "Trae a un amigo. Cuando juegue " + Invitados.HORAS + " horas, tendréis uno cada uno, a juego." : "Juega " + Invitados.HORAS + " horas tras decir quién te ha invitado.",
			"A juego con el de tu amigo. Os une un cordel al estar cerca.", "Con un amigo", () -> l.objeto(j), Accion.ir("Traer a un amigo", Invitados::abrir)
		));
	}

	private static Pieza deFiesta(ServerPlayer j, Fiestas.Premio f) {
		return personal(
			j, f.modelo(), f.nombre(), 0xC79BFF, f.ganado(), "Completa la historia de " + f.fiesta() + ". No volverá a salir.", f.motivo() + ". No protege.", "Hasta que acabe",
			() -> f.objeto().apply(j), Accion.ir("Ver la fiesta", f.abrir())
		);
	}

	/** Lo que solo puede llevar quien lo ganó, que se recupera si lo pierde. */
	private static Pieza personal(ServerPlayer j, String modelo, String nombre, int color, boolean ganado, String como, String que, String pide, Supplier<ItemStack> objeto, Accion ir) {
		Predicate<ItemStack> es = es(nombre).and(i -> j.getUUID().equals(Recompensas.dueno(i)));
		Sitio s = ganado ? donde(j, es) : Sitio.NINGUNO;
		return new Pieza(
			modelo, nombre, color, "&e", Items.LEATHER_HELMET, ganado ? que : como, !ganado ? pide : s == Sitio.NINGUNO ? "Conseguido" : pie(s),
			!ganado ? Estado.FALTA : s == Sitio.CABEZA ? Estado.EN_USO : Estado.TIENE, ganado ? ponerse(j, es, s, objeto) : ir
		);
	}

	// --- Lo que se compra en una tienda o sale de una cápsula, y no se viste ------------------------------------------

	private static final Map<String, String> TIENDAS = Map.of(Bazar.CLAVE, "Ir al Bazar", Instrumentos.CLAVE, "Ir a Musicalvos", Sastreria.CLAVE, "Ir a la Sastrería", Arsenal.CLAVE, "Ir a la Armería");

	/** Por qué ahora no se puede mover lo que tiene, o null. */
	private static String impide(ServerPlayer j) {
		return Juegos.juega(j) ? "Termina antes el juego" : Obra.activa(j) ? "Sal del modo creativo" : !Proteccion.ciudad(j) ? "Solo en la ciudad" : null;
	}

	private static Accion mover(ServerPlayer j, String texto, Function<ServerPlayer, String> hacer) {
		String no = impide(j);
		return no != null ? Accion.nada(no) : Accion.hacer(texto, q -> impide(q) != null ? impide(q) + "." : hacer.apply(q));
	}

	/** Del baúl al inventario. */
	private static String sacar(ServerPlayer j, Predicate<ItemStack> es) {
		if (j.getInventory().getFreeSlot() < 0) {
			return Compras.LLENO + " Deja un hueco libre.";
		}
		ItemStack i = Baul.sacar(j, es);
		if (i.isEmpty()) {
			return null;
		}
		j.getInventory().placeItemBackInInventory(i, Prediction.SERVER_ONLY);
		Mercado.asentar(j);
		return "Lo tienes en tu inventario.";
	}

	/** Lo que se puede hacer con uno, según dónde esté. @param e su exposición, o null. @param clave la que tiene allí. @param otro le da otro igual si lo ha perdido */
	private static Accion segun(ServerPlayer j, Sitio s, Expositor.Expuesto e, String clave, Predicate<ItemStack> es, Function<ServerPlayer, String> otro) {
		return switch (s) {
			case EXPUESTO -> Accion.hacer(e.sitio == null ? "Recogerlo" : "Recoger de mi parcela", q -> Expositor.recoger(q, e));
			case BAUL -> mover(j, "Sacar del baúl", q -> sacar(q, es));
			case NINGUNO -> mover(j, "Recuperar gratis", otro);
			default -> Parcelas.de(j.getUUID()).isEmpty() ? Accion.nada("Lo llevas encima") : Accion.ir("Exponer en mi parcela", q -> Expositor.exponer(q, clave));
		};
	}

	private static String pie(Sitio s, Expositor.Expuesto e) {
		return s == Sitio.NINGUNO ? "No lo llevas encima" : s != Sitio.EXPUESTO ? pie(s) : e.sitio == null ? "De camino a tu baúl" : "Expuesto en tu parcela " + e.parcela();
	}

	/** Un instrumento, un juguete o un complemento para la espalda. */
	static Pieza objeto(ServerPlayer j, Feria.Objeto o) {
		UUID id = j.getUUID();
		if (!Feria.tiene(id, o)) {
			return falta(j, o.clave(), o.nombre(), o.rareza(), o.que(), o.como(), o.enCapsula(), o.como() != null && !Botin.es(o.clave()) ? "Torneo del viernes" : null);
		}
		boolean complemento = o.clase() == Feria.Clase.ESPALDA, puesto = o.espalda() && o.clave().equals(Parcelas.cuenta(id).espalda);
		Predicate<ItemStack> es = Feria.es(o);
		Expositor.Expuesto e = complemento ? null : Expositor.cual(j, o);
		Sitio s = complemento ? Sitio.ENCIMA : e != null ? Sitio.EXPUESTO : donde(j, es);
		Accion a = o.espalda() && (puesto || s == Sitio.ENCIMA) ? Accion.hacer(puesto ? "Quitármelo de la espalda" : "Llevarlo a la espalda", q -> {
			Taller.aLaEspalda(q, o);
			return puesto ? "Ya no lo llevas a la espalda." : Espalda.conCapa(q) ? "Ya lo llevas a la espalda, en lugar de tu capa." : "Ya lo llevas a la espalda. Los demás también lo ven.";
		}) : segun(j, s, e, "f" + o.clave(), es, q -> Taller.devolver(q, o));
		return new Pieza(
			"arma/" + o.clave(), o.nombre(), o.rareza().tinte, o.rareza().color, Items.PAPER, s == Sitio.NINGUNO ? "Es tuyo, pero no está ni en tu inventario ni en tu baúl. Recupéralo: es gratis." : o.que(),
			puesto ? "A tu espalda" : complemento ? "Es tuyo" : pie(s, e), puesto ? Estado.EN_USO : Estado.TIENE, a
		);
	}

	/** Un arma especial o un escudo de los de Fausto. */
	static Pieza arma(ServerPlayer j, Armas.Arma a) {
		UUID id = j.getUUID();
		String que = (a.escudo() ? "" : a.tipo().cifras() + (a.tipo().diamante() ? " · De diamante" : "") + ". ") + a.que();
		if (!Armas.tiene(id, a)) {
			return falta(j, a.clave(), a.nombre(), a.rareza(), que, a.como(), !a.escudo(), a.como() == null || Botin.es(a.clave()) ? null : Taller.progreso(j, a).replace("Llevas ", ""));
		}
		Predicate<ItemStack> es = i -> a.clave().equals(Armas.puesto(i)) && Armas.suya(id, i);
		Expositor.Expuesto e = Expositor.cual(j, a);
		Sitio s = e != null ? Sitio.EXPUESTO : donde(j, es);
		boolean perdida = s == Sitio.NINGUNO, rota = !perdida && e == null && Armas.gastada(j, a);
		return new Pieza(
			"arma/" + a.clave(), a.nombre(), a.rareza().tinte, a.rareza().color, Items.PAPER, perdida ? "No está ni en tu inventario ni en tu baúl. Recibirás otro ejemplar gratis, sin encantamientos e igual de gastado. El anterior dejará de servir." : que,
			rota ? "Necesita una reparación" : pie(s, e), Estado.TIENE, rota ? Accion.ir("Repararlo en el Taller", q -> Mostrador.guiar(q, MenuTaller.CLAVE)) : segun(j, s, e, "a" + a.clave(), es, q -> Taller.recuperar(q, a))
		);
	}

	/** Uno que aún no tiene. Con vales suficientes se canjea aquí mismo; si no, el botón lleva a su tienda o a donde se gana. @param gana lo que le falta para ganarlo, si no se vende ni sale en el asalto */
	private static Pieza falta(ServerPlayer j, String clave, String nombre, Premios.Rareza r, String que, String como, boolean canjeable, String gana) {
		int cuesta = canjeable && como == null ? Taller.enVales(clave) : 0;
		String tienda = Bazar.puesto(clave);
		Accion a = como != null ? Accion.ir(Botin.es(clave) ? "Ver el asalto" : "Ver los juegos", MenuJuegos::abrir)
			: Instrumentos.vende(clave) && Trompeta.aMedias(j) ? Accion.nada("Termina antes el encargo de Lola")
			: cuesta > 0 && Parcelas.cuenta(j.getUUID()).vales >= cuesta ? Accion.preguntar(Precio.boton("Canjear", Taller.vales(cuesta)), "¿Canjear " + Taller.vales(cuesta) + " por «" + nombre + "»?", q -> Taller.porVales(q, clave))
			: Accion.ir(TIENDAS.get(tienda), q -> Mostrador.guiar(q, tienda));
		return new Pieza(
			"arma/" + clave, nombre, r.tinte, r.color, Items.PAPER, como == null ? que : que + " " + como, como == null ? "¤" + Texto.numero(Bazar.precioPara(j.getUUID(), clave)) : gana != null ? gana : "Sábado, 22:00", Estado.FALTA, a
		);
	}

	/** La ficha de un premio de la Calvomática, o null si es de los que se gastan. */
	static Pieza de(ServerPlayer j, Premios.Premio p) {
		return p.arma() != null ? arma(j, p.arma()) : p.feria() != null ? objeto(j, p.feria()) : p.aura() != null ? aura(j, p.aura()) : Premios.esGorro(p) ? gorro(j, p) : null;
	}

	// --- Los premios de las obras -------------------------------------------------------------------------------

	private static Accion conseguir(ServerPlayer j, Monumento m, Premio p) {
		int puesto = Recompensas.puesto(j.getUUID(), m);
		return !m.empezada() ? Accion.nada("Desde el " + m.fecha()) : !m.terminada() ? Accion.ir("Aportar a la obra", q -> MenuMonedas.obra(q, m))
			: Accion.nada(p.precio > 0 ? "La obra ha terminado" : puesto == 0 ? "No has aportado" : puesto > p.puestos ? "Tu puesto: " + puesto + ".º" : "Aportaste ¤" + Parcelas.aportado(j.getUUID(), m));
	}

	/** El de una criatura de la noche de caza. */
	private static Pieza trofeo(ServerPlayer j, Especie x) {
		UUID id = j.getUUID();
		Miniaturas.Figura f = Miniaturas.Figura.de(x);
		boolean suyo = Parcelas.cuenta(id).trofeos.contains(x.clave), puesto = suyo && Miniaturas.puesta(id, f) != null;
		Accion a = !suyo ? Accion.nada("Noche de caza") : Parcelas.de(id).isEmpty() ? Accion.nada("Necesitas una parcela")
			: Accion.ir(puesto ? "Mover o guardar" : "Colocar en mi parcela", q -> {
				if (Viajes.enCasa(q)) {
					Miniaturas.colocar(q, f);
				}
			});
		return new Pieza(
			f.clave, x.apodo(), x.color, "&d", x.icono, suyo ? "Tu trofeo por vencer " + x.en("a") + "." : "Vence " + x.en("a") + " en la noche de caza, el miércoles a las 21:00.",
			puesto ? "En tu parcela" : suyo ? "Guardado" : "Miércoles, 21:00", puesto ? Estado.EN_USO : suyo ? Estado.TIENE : Estado.FALTA, a
		);
	}

	/** Una de las piezas que solo salen en el asalto. */
	private static Pieza botin(ServerPlayer j, Botin.Pieza x) {
		UUID id = j.getUUID();
		boolean suya = Botin.tiene(id, x), trono = x == Botin.Pieza.TRONO, puesta = suya && (trono ? Miniaturas.puesta(id, Miniaturas.Figura.TRONO) != null : x.clave.equals(Parcelas.cuenta(id).espalda));
		Feria.Objeto lleva = Feria.de(x.clave);
		Accion a = !suya ? Accion.ir("Ver el asalto", MenuJuegos::abrir)
			: lleva != null ? Accion.hacer(puesta ? "Quitármelo" : "Llevarlo puesto", q -> {
				Taller.aLaEspalda(q, lleva);
				return puesta ? "Ya no lo llevas puesto." : "Ya lo llevas puesto.";
			})
			: !trono ? arma(j, Armas.de(x.clave)).accion()
			: Parcelas.de(id).isEmpty() ? Accion.nada("Necesitas una parcela") : Accion.ir(puesta ? "Mover o guardar" : "Colocar en mi parcela", q -> {
				if (Viajes.enCasa(q)) {
					Miniaturas.colocar(q, Miniaturas.Figura.TRONO);
				}
			});
		return new Pieza(
			trono ? Miniaturas.Figura.TRONO.clave : "arma/" + x.clave, x.nombre, DORADO, "&6", trono ? Items.CREEPER_HEAD : lleva != null ? Items.LEATHER_CHESTPLATE : Items.MACE,
			suya ? Character.toUpperCase(x.que.charAt(0)) + x.que.substring(1) + "." : "A veces sale en el botín del asalto del Rey Creeper.",
			!suya ? "Sábado, 22:00" : puesta ? trono ? "En tu parcela" : "En uso" : trono ? "Guardado" : "Conseguido", puesta ? Estado.EN_USO : suya ? Estado.TIENE : Estado.FALTA, a
		);
	}

	private static Pieza premio(ServerPlayer j, Monumento m, Premio p) {
		UUID id = j.getUUID();
		boolean suyo = Recompensas.tiene(id, m, p);
		String pide = p.precio > 0 ? Texto.numero(Math.min(Parcelas.aportado(id, m), p.precio)) + " de ¤" + Texto.numero(p.precio) : "Del 1.º al " + p.puestos + ".º";
		String como = p.precio > 0 ? "Se consigue al aportar ¤" + Texto.numero(p.precio) + " " + m.a() + "." : "Para los " + (p.puestos == 3 ? "tres" : "cinco") + " que más aporten " + m.a() + (m.minimo() > 0 ? ", desde ¤" + m.minimo() : "") + ".";
		String clave, que = como, pie = suyo ? "Conseguido" : pide;
		Estado e = suyo ? Estado.TIENE : Estado.FALTA;
		Accion a = suyo ? null : conseguir(j, m, p);
		int color = p.rareza.color;
		String nombre = p.nombre(m);
		switch (p) {
			case TITULO -> {
				boolean puesto = suyo && m.titulo.equals(Clase.TITULO.puesto(id));
				clave = "titulo/" + m.titulo.clave();
				nombre = m.titulo.nombre();
				color = m.titulo.color();
				if (suyo) {
					que = "Título por aportar " + m.a() + ". Se muestra junto a tu nombre, en el chat y sobre tu cabeza.";
					a = alternar(Clase.TITULO, m.titulo, puesto);
				}
				if (puesto) {
					pie = "En uso";
					e = Estado.EN_USO;
				}
			}
			case FIGURA -> {
				clave = m.clave + "/figura";
				if (suyo) {
					que = "Tu figura está en la plaza de la estatua.";
					pie = "En la plaza";
					a = Accion.nada("Tu puesto: " + Recompensas.puesto(id, m) + ".º");
				}
			}
			case MINIATURA -> {
				clave = m.clave + "/miniatura";
				if (suyo) {
					boolean puesta = Miniaturas.puesta(id, Miniaturas.Figura.de(m)) != null;
					que = "La estatua en pequeño, para tu parcela.";
					pie = puesta ? "En tu parcela" : "Guardada";
					e = puesta ? Estado.EN_USO : Estado.TIENE;
					a = Parcelas.de(id).isEmpty() ? Accion.nada("Necesitas una parcela") : Accion.ir(puesta ? "Mover o guardar" : "Colocar en mi parcela", q -> {
						if (Viajes.enCasa(q)) {
							Miniaturas.colocar(q, Miniaturas.Figura.de(m));
						}
					});
				}
			}
			default -> {
				clave = Recompensas.modelo(m, p.pieza(m).modelo());
				if (suyo) {
					Predicate<ItemStack> es = es(p.pieza(m).completo()).and(i -> id.equals(Recompensas.dueno(i)));
					Sitio s = donde(j, es);
					que = "Premio por aportar " + m.a() + ". Es decorativo: no protege.";
					if (s != Sitio.NINGUNO) {
						pie = pie(s);
					}
					e = s == Sitio.CABEZA ? Estado.EN_USO : Estado.TIENE;
					a = ponerse(j, es, s, () -> Recompensas.objeto(j, m, p));
				}
			}
		}
		return new Pieza(clave, nombre, color, p.rareza.letra, p.icono(m), que, pie, e, a);
	}
}
