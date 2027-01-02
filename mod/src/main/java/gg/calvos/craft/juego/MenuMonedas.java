package gg.calvos.craft.juego;

import gg.calvos.craft.PaqueteRecursos;
import gg.calvos.craft.juego.Recompensas.Premio;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.dialog.ActionButton;
import net.minecraft.server.dialog.DialogAction;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/**
 * «Mis monedas»: el saldo y en qué se puede gastar. El dibujo sale de herramientas/generar_menu_monedas.py; el fondo, la cabecera y los botones son los de las misiones.
 * Nada de lo que se vende aquí da ventaja en los combates.
 */
final class MenuMonedas extends Compras {
	private static final Lamina LAMINA = new Lamina("menu_monedas.json", "monedas_menu");
	private static final int[] APORTES = {50, 200, 1000};
	/** Hasta esta fase solo se ve el pedestal, igual en todas las obras. */
	private static final int PEDESTAL = 3;

	static final String TITULO = "Mis monedas";

	private final UUID id;
	/** La que se ve, y cuánto quiere aportar. */
	private Monumento obra;
	private int aporte = APORTES[0];

	private MenuMonedas(int id, Inventory inventario, ServerPlayer j, Monumento obra) {
		super(id, inventario, j);
		this.obra = obra;
		this.id = j.getUUID();
		this.colocar();
	}

	/** En qué se gastan y de dónde salen. */
	static void abrir(ServerPlayer j) {
		UUID id = j.getUUID();
		Monumento m = Monumento.ultima();
		int busca = SeBusca.buscados().size();
		Ventanas.abrir(
			j, "&l" + TITULO, true, DialogAction.CLOSE, List.of(Ventanas.saldo(j)), List.of(),
			List.of(
				opcion("baul", "purple_shulker_box", Baul.completo(id) ? "Mi baúl" : "Ampliar el baúl", Baul.estado(id), "/baul ampliar"),
				opcion("calvomatica", "calvoscraft:premio_tirada", "Calvomática", "Premios a cambio de monedas", "/calvomatica"),
				opcion("coleccion", "name_tag", "Mi colección", "Títulos, entradas y auras", "/perfil coleccion"),
				opcion("estatuas", "nether_star", "Estatua", m.titular() + punto(m), "/monedas estatua"),
				opcion("busca", "target", "Se busca", busca == 0 ? "Sin recompensas" : busca == 1 ? "Una recompensa" : busca + " recompensas", "/sebusca"),
				opcion("monedas", "gold_ingot", "Conseguir monedas", "Todas las formas de ganarlas", "/monedas ganar")
			), Ventanas.boton("Cerrar", null, 100, null), 2
		);
	}

	private static ActionButton opcion(String figura, String icono, String nombre, String detalle, String orden) {
		ActionButton b = Ventanas.boton(icono, nombre, "&7" + detalle, 150, Ventanas.orden(orden));
		return Ventanas.con(b, "figura=" + figura);
	}

	static void obra(ServerPlayer j, Monumento obra) {
		mostrar(j, new MenuMonedas(0, j.getInventory(), j, obra).saludo(), (id, inventario) -> new MenuMonedas(id, inventario, j, obra));
	}

	// --- Con el modpack, la estatua en 3D (cliente/ObraPropia.java) ---------------------------------------------

	@Override
	protected boolean enVentana() {
		return true;
	}

	@Override
	protected VentanaDeMenu ventana(String frase) {
		Monumento m = this.obra;
		VentanaDeMenu v = new VentanaDeMenu(this.jugador, "obra", "estatuas", m.titular()).dato("titulo", m.titular()).dato("monedas", this.saldo()).dato("caro", CARO)
			.dato("obra", m.clave).dato("color", m.titulo.color()).dato("fase", m.fase()).dato("fases", Monumento.FASES).dato("donde", m.donde())
			.dato("suyo", Parcelas.aportado(this.id, m)).dato("puesto", Recompensas.puesto(this.id, m)).dato("saluda", this.saludo());
		if (!frase.isEmpty() && !frase.equals(this.saludo())) {
			v.dato("dice", frase);
		}
		if (!m.empezada()) {
			v.dato("desde", m.fecha());
		} else if (!m.terminada()) {
			int[] l = this.importes();
			v.dato("lleva", m.lleva()).dato("meta", m.meta()).dato("importes", Arrays.stream(l).mapToObj(String::valueOf).collect(Collectors.joining("/"))).hace("aportar", VentanaDeMenu.cada(l.length, k -> this.aportar(l[k])));
			for (int k = 0; k < l.length; k++) {
				v.dato("a" + k, l[k] > this.saldo() ? "GRIS " + leFaltan(this.jugador, l[k]) : "ORO " + rotulo("Aportar", l[k]));
			}
		}
		for (int i = 0; i < 2; i++) {
			Monumento otra = this.otra(i * 2 - 1);
			if (otra != null) {
				v.dato(i == 0 ? "anterior" : "siguiente", otra.rotulo()).hace(i == 0 ? "anterior" : "siguiente", () -> {
					this.obra = otra;
					this.cambiar();
				});
			}
		}
		for (Premio p : Premio.values()) {
			String clave = clave(m, p);
			v.cosa("p" + p.ordinal(), nombre(m, p), null, ItemStack.EMPTY,
				VentanaDeMenu.marcas("premio", clave, "color", p == Premio.TITULO ? m.titulo.color() : p.rareza.color, "precio", p.precio, "como", como(p), "tuyo", Recompensas.tiene(this.id, m, p) ? 1 : null),
				List.of(() -> MenuColeccion.obra(this.jugador, m, clave)));
		}
		List<Map.Entry<UUID, Integer>> primeros = Parcelas.mecenas(m, 3);
		for (int i = 0; i < primeros.size(); i++) {
			UUID q = primeros.get(i).getKey();
			v.cosa("m" + i, Parcelas.nombre(q), null, SeBusca.cabeza(q), VentanaDeMenu.marcas("mecenas", i + 1, "yo", q.equals(this.id) ? 1 : null), List.of());
		}
		return v.hace("premios", this::premios);
	}

	/** La de «Mi colección». */
	private static String clave(Monumento m, Premio p) {
		return p == Premio.TITULO ? "titulo/" + m.titulo.clave() : p == Premio.FIGURA || p == Premio.MINIATURA ? m.clave + "/" + p.name().toLowerCase(Locale.ROOT) : Recompensas.modelo(m, p.pieza(m).modelo());
	}

	private static String nombre(Monumento m, Premio p) {
		return p == Premio.TITULO ? "Título «" + m.titulo.nombre() + "»" : p.nombre(m);
	}

	private static String como(Premio p) {
		return p.precio > 0 ? "al aportar ¤" + Texto.numero(p.precio) : "para los " + (p.puestos == 3 ? "tres" : "cinco") + " que más aporten";
	}

	/** Lo que se puede aportar de una vez: nunca más de lo que falta. */
	private int[] importes() {
		int falta = this.obra.meta() - this.obra.lleva();
		return Arrays.stream(APORTES).map(n -> Math.min(n, falta)).distinct().toArray();
	}

	// --- En Bedrock, con el mismo reparto que una tienda --------------------------------------------------------

	@Override
	protected Aspecto aspecto(String frase) {
		if (!this.tactil) {
			return null;
		}
		ServerPlayer j = this.jugador;
		Monumento m = this.obra;
		Aspecto l = Aspecto.taquilla(j, "estatuas", m.titular(), frase.isEmpty() ? this.saludo() : frase);
		List<Monumento> obras = Monumento.anunciadas();
		int primera = Math.clamp(obras.indexOf(m) - Aspecto.EN_FILA / 2, 0, Math.max(0, obras.size() - Aspecto.EN_FILA));
		for (Monumento otra : obras.subList(primera, Math.min(obras.size(), primera + Aspecto.EN_FILA))) {
			l.pestana(otra.rotulo(), otra == m, () -> {
				this.obra = otra;
				this.cambiar();
			});
		}
		boolean fin = m.terminada(), abierta = m.empezada() && !fin;
		int suyo = Parcelas.aportado(this.id, m), fase = m.empezada() ? m.fase() : Monumento.FASES;
		List<Component> que = new ArrayList<>();
		if (abierta) {
			que.add(linea("&e" + Texto.numero(m.lleva()) + " de ¤" + Texto.numero(m.meta())));
		}
		if (m.empezada()) {
			que.add(linea("&7Has aportado &f¤" + Texto.numero(suyo)));
		}
		if (!fin) {
			que.add(linea(Arrays.stream(Premio.values()).filter(q -> q.precio > suyo).findFirst().map(p -> "&7Próximo premio: &f" + nombre(m, p) + "&7. Te faltan &e¤" + Texto.numero(p.precio - suyo)).orElse("&7Ya tienes los premios que se consiguen con monedas.")));
		}
		List<Aspecto.Toque> toques = new ArrayList<>();
		if (abierta) {
			// El primero, más ancho, dice qué hace; en los otros basta la cantidad. El que espera el segundo toque pasa a ser el primero.
			int espera = this.seguro ? this.aporte : 0;
			for (int n : Arrays.stream(this.importes()).boxed().sorted(Comparator.comparing(n -> n != espera)).toList()) {
				boolean antes = this.seguro;
				this.seguro = n == espera;
				Orden o = this.compra(rotulo("Aportar", n), n, Compras.quedaran(j, n) + " No se devuelven.", () -> this.aportar(n));
				this.seguro = antes;
				toques.add(new Aspecto.Toque(MenuColeccion.papel(o.dibujo()), toques.isEmpty() ? o.texto() : "¤" + Texto.numero(n), () -> {
					this.seguro &= n == this.aporte;
					this.aporte = n;
					o.accion().run();
				}));
			}
		} else {
			toques.add(new Aspecto.Toque(Aspecto.Papel.ORO, fin ? "Ver mis premios" : "Ver los premios", this::premios));
		}
		l.articulo(fin ? 't' : 'x', fin ? "Hecha" : abierta ? 100L * m.lleva() / m.meta() + " %" : "Pronto", fin ? "Obra terminada" : abierta ? "Fase " + (fase + 1) + " de " + Monumento.FASES : "Empieza el " + m.fecha(),
			Formularios.imagen("calvoscraft:monumento/" + (fase < PEDESTAL ? "fase" : m.clave) + fase), que, toques, true);
		for (Premio p : Premio.values()) {
			boolean tiene = Recompensas.tiene(this.id, m, p);
			String clave = clave(m, p), como = como(p);
			l.articulo(tiene ? 't' : p.precio > 0 ? 'a' : 'x', tiene ? "Tuyo" : p.precio > 0 ? Texto.numero(p.precio) : "1.º a " + p.puestos + ".º", nombre(m, p), Formularios.imagen(j, Formularios.dibujo(icono(p.icono(m), ""), clave)),
				List.of(linea(tiene ? "&aConseguido" : "&e" + Character.toUpperCase(como.charAt(0)) + como.substring(1)), linea("&7" + p.que(m))), List.of(new Aspecto.Toque(Aspecto.Papel.AZUL, "Ver en mi colección", () -> MenuColeccion.obra(j, m, clave))), false);
		}
		return l;
	}

	private void aportar(int n) {
		if (n > this.saldo()) {
			this.contestar(faltan(this.jugador, n));
			return;
		}
		int puestas = this.obra.aportar(this.jugador, n);
		this.sonar(puestas > 0);
		this.contestar(puestas > 0 ? Recompensas.tras(this.jugador, this.obra, puestas) : this.saludo());
	}

	// --- Qué toca en cada pantalla ------------------------------------------------------------------------

	@Override
	protected String saludo() {
		return this.obra.terminada() ? "La ciudad ha completado la obra." : this.obra.empezada() ? "Una estatua que levantamos entre todos." : "La próxima estatua de la ciudad.";
	}

	/** La obra anterior o la siguiente de las que se pueden ver, o null si no hay más. */
	private Monumento otra(int paso) {
		List<Monumento> l = Monumento.anunciadas();
		int i = l.indexOf(this.obra) + paso;
		return i < 0 || i >= l.size() ? null : l.get(i);
	}

	private void cambiar() {
		this.seguro = false;
		this.contestar(this.saludo());
	}

	private Orden orden() {
		Monumento m = this.obra;
		if (m.terminada()) {
			return new Orden("aceptar", "Ver mis premios", Items.GOLD_BLOCK, this::premios);
		}
		if (!m.empezada()) {
			return new Orden("aceptar", "Ver los premios", Items.CHEST, this::premios);
		}
		int n = Math.min(this.aporte, m.meta() - m.lleva());
		return this.compra(Compras.rotulo("Aportar", n), n, "¿Aportar ¤" + n + "? No se devuelven.", () -> this.aportar(n));
	}

	private void premios() {
		MenuColeccion.obra(this.jugador, this.obra, null);
	}

	/** Se lee detrás del nombre de la obra. */
	private static String punto(Monumento m) {
		return !m.empezada() ? ", desde el " + m.fecha() : m.terminada() ? ": obra terminada" : ": fase " + (m.fase() + 1) + " de " + Monumento.FASES;
	}

	// --- El dibujo ----------------------------------------------------------------------------------------

	private static String arte(String clave) {
		return LAMINA.datos.get(clave).getAsString();
	}

	private static String arte(String clave, int cual) {
		return LAMINA.datos.getAsJsonArray(clave).get(cual).getAsString();
	}

	private static String arte(String clave, int cual, int estado) {
		return LAMINA.datos.getAsJsonArray(clave).get(cual).getAsJsonArray().get(estado).getAsString();
	}

	@Override
	protected int tono() {
		return Titulos.color("estatuas");
	}

	@Override
	protected Component titulo(String frase) {
		if (!PaqueteRecursos.tiene(this.jugador)) {
			return Texto.de("&0&l" + this.obra.titular()); // No deja sitio para el saldo, que va en su icono.
		}
		MutableComponent t = MenuMisiones.cabecera(this.jugador, "estatuas", this.obra.titular(), frase);
		this.dibujarObra(t);
		return t.append(this.pie(this.orden()));
	}

	private void dibujarObra(MutableComponent t) {
		Monumento m = this.obra;
		boolean fin = m.terminada(), antes = !m.empezada();
		int lleno = fin ? 20 : antes ? 0 : Math.min(19, 20 * m.lleva() / m.meta());
		String arriba = fin ? "Obra terminada" : antes ? "Próximamente" : "Fase " + (m.fase() + 1) + " de " + Monumento.FASES;
		String medio = fin ? "Gracias a la ciudad" : antes ? "Empieza el " + m.fecha() : Texto.numero(m.lleva()) + " de ¤" + Texto.numero(m.meta());
		t.append(LAMINA.pieza(arte("obra"))).append(LAMINA.pieza(LAMINA.datos.getAsJsonObject("fases").getAsJsonArray(m.clave).get(antes ? Monumento.FASES : m.fase()).getAsString()))
			.append(LAMINA.pieza(arte("progreso", lleno)))
			.append(LAMINA.escribir("moneda_obra", 9, 92, arriba, CLARO)).append(LAMINA.escribir("moneda_obra0", 6.6, 92, medio, ORO))
			.append(LAMINA.escribir("moneda_suyo", 5.8, 92, "Has aportado", SUAVE)).append(LAMINA.escribir("moneda_suyo0", 11, 92, "¤" + Texto.numero(Parcelas.aportado(this.id, m)), CLARO));
		for (int i = 0; i < 2; i++) {
			if (this.otra(i * 2 - 1) != null) {
				t.append(LAMINA.pieza(arte("flechas", i)));
			}
		}
		String premios = this.conseguidos();
		t.append(LAMINA.escribir("moneda_obra2", 6.4, 157 - LAMINA.ancho(premios, 6.4), premios, ORO));
		if (!fin && !antes) {
			for (int i = 0; i < APORTES.length; i++) {
				boolean este = APORTES[i] == this.aporte;
				t.append(LAMINA.pieza(arte("aportes", i, este ? 1 : 0)))
					.append(LAMINA.escribir("moneda_aporte", 7, Math.round(5.1 + 56.5 * i) + 21.5, String.valueOf(APORTES[i]), este ? ORO : CLARO));
			}
		}
		this.dibujarPremio(t, !fin && !antes);
	}

	/** La ficha: el próximo premio que da la obra y lo que falta para conseguirlo. @param abierta si ya se puede aportar */
	private void dibujarPremio(MutableComponent t, boolean abierta) {
		int suyo = Parcelas.aportado(this.id, this.obra);
		Premio p = Arrays.stream(Premio.values()).filter(q -> q.precio > suyo).findFirst().orElse(null);
		t.append(Pie.rotulo(abierta ? "Cuánto quieres aportar" : "Premios de la obra", ""));
		if (!abierta) {
			// Sin botones de aportar, una frase en su sitio.
			t.append(LAMINA.centrar("moneda_aporte", 7, 88, this.obra.terminada() ? "Ya no admite aportaciones" : "Podrás aportar desde el " + this.obra.fecha(), SUAVE));
		}
		t.append(LAMINA.pieza(arte("siguiente")))
			.append(LAMINA.escribir("moneda_premio", 5.8, 12, p == null ? "Premios por monedas" : "Próximo premio", SUAVE))
			.append(LAMINA.escribir("moneda_premio0", 8, 12, p == null ? "Todos conseguidos" : LAMINA.recortar(p.nombre(this.obra), 8, 92), CLARO));
		if (p != null) {
			String falta = "Faltan ¤" + Texto.numero(p.precio - suyo);
			t.append(LAMINA.escribir("moneda_premio1", 6.6, 164 - LAMINA.ancho(falta, 6.6), falta, ORO));
		}
		int n = p == null ? 20 : suyo == 0 ? 0 : Math.clamp(20L * suyo / p.precio, 1, 19);
		if (n > 0) {
			t.append(LAMINA.pieza(arte("tramo", n - 1)));
		}
	}

	/** Cuántos de los que se consiguen con monedas tiene ya. */
	private String conseguidos() {
		List<Premio> l = Arrays.stream(Premio.values()).filter(p -> p.precio > 0).toList();
		return l.stream().filter(p -> Recompensas.tiene(this.id, this.obra, p)).count() + " de " + l.size();
	}

	// --- Los botones --------------------------------------------------------------------------------------

	@Override
	protected void rellenar() {
		Monumento m = this.obra;
		if (!this.dibujado) {
			List<String> l = new ArrayList<>(List.of("&f" + (m.terminada() ? "Obra terminada" : m.empezada() ? "Fase " + (m.fase() + 1) + " de " + Monumento.FASES : "Empieza el " + m.fecha())));
			if (m.empezada()) {
				if (!m.terminada()) {
					l.add("&e" + m.lleva() + " de ¤" + m.meta());
				}
				l.add("&7Tú has aportado &f¤" + Parcelas.aportado(this.id, m));
			}
			l.add("&7Tienes &e¤" + Texto.numero(this.saldo()));
			this.getContainer().setItem(13, icono(Items.GOLD_BLOCK, "&6&l" + m.titular(), l.toArray(String[]::new)));
		}
		for (int i = 0; i < 2; i++) {
			Monumento otra = this.otra(i * 2 - 1);
			if (otra != null) {
				this.boton(this.entero() ? 9 + 3 * i : 11 + 4 * i, 1, this.entero() ? 5 : 1, icono(Items.ARROW, "&e" + otra.titular(), i == 0 ? "&7La obra anterior" : "&7La obra siguiente"), q -> {
					this.obra = otra;
					this.cambiar();
				}, 11 + 62 * i, 75, 10, 10);
			}
		}
		for (int i = 0; i < APORTES.length && m.empezada() && !m.terminada(); i++) {
			int n = APORTES[i];
			this.boton((this.entero() ? FICHA : 36) + i * 3, 3, 1, icono(n == this.aporte ? Items.RAW_GOLD : Items.GOLD_NUGGET, (n == this.aporte ? "&e&l" : "&f") + "¤" + n), q -> {
				this.aporte = n;
				this.seguro = false;
				this.contestar(this.saludo());
			}, 5 + 56.5 * i, 140.4, 53, 14);
		}
		this.boton(this.entero() ? 50 : 31, this.entero() ? 4 : 1, 1, icono(Items.CHEST, "&eMis premios", "&7Los que consigues al aportar", "&f" + this.conseguidos()), q -> this.premios(), 92, 105.4, 75.5, 15.4);
		this.abajo(this::orden);
	}
}
