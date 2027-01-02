package gg.calvos.craft.juego;

import gg.calvos.craft.CalvosCraft;
import gg.calvos.craft.Marca;
import gg.calvos.craft.PaqueteRecursos;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.Deque;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import java.util.function.IntUnaryOperator;
import java.util.stream.Collectors;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.ItemLore;

/** Los carteles de «Se busca» y cómo poner uno. El dibujo sale de herramientas/generar_menu_se_busca.py. */
final class MenuSeBusca extends Compras {
	private static final Lamina LAMINA = new Lamina("menu_se_busca.json", "busca_menu"), COMUN = MenuMisiones.LAMINA;
	private static final int TINTA = 0x4A2A14, SELLO = 0x9E2B25;
	private static final int[] IMPORTES = {50, 200, 500};
	private static final int CARTELES = 3;
	/** Con el panel entero: los de los carteles grandes y seis más debajo. */
	private static final int BUSCADOS = 9;

	private enum Pantalla {
		CARTELES, ELEGIR, PAGAR
	}

	private Pantalla pantalla = Pantalla.CARTELES;
	private int hoja, importe = IMPORTES[0];
	/** A quién se busca, en la pantalla de pagar. */
	private UUID quien;

	/** Las pantallas por las que ha pasado, con la última delante. */
	private record Pasada(Pantalla pantalla, UUID quien, int hoja) {
	}

	private final Deque<Pasada> pasadas = new ArrayDeque<>();

	private MenuSeBusca(int id, Inventory inventario, ServerPlayer j, UUID quien) {
		super(id, inventario, j);
		if (quien != null) {
			this.quien = quien;
			this.pantalla = Pantalla.PAGAR;
		}
		this.colocar();
	}

	static void abrir(ServerPlayer j) {
		abrir(j, null);
	}

	/** @param quien a quien se quiere buscar, o null para ver los carteles */
	static void abrir(ServerPlayer j, UUID quien) {
		mostrar(j, new MenuSeBusca(0, j.getInventory(), j, quien).saludo(), (id, inventario) -> new MenuSeBusca(id, inventario, j, quien));
	}

	@Override
	protected boolean enVentana() {
		return true;
	}

	/** Con el modpack, un tablón con el cartel de quien se elija (cliente/SeBuscaPropia.java): allí se ve a todos a la vez, y cuánto se ofrece se elige junto al cartel. */
	@Override
	protected VentanaDeMenu ventana(String frase) {
		VentanaDeMenu v = new VentanaDeMenu(this.jugador, "sebusca", "busca", "Se busca").dato("monedas", this.saldo()).dato("caro", CARO)
			.dato("importes", juntos(n -> n)).dato("cobran", juntos(SeBusca::cobra));
		if (!frase.isEmpty() && !frase.equals(this.saludo())) {
			v.dato("dice", frase);
		}
		List<UUID> buscados = SeBusca.buscados(), otros = new ArrayList<>(this.conectados().stream().map(ServerPlayer::getUUID).filter(id -> !buscados.contains(id)).toList());
		if (this.quien != null) {
			v.dato("elegido", this.quien);
			if (!buscados.contains(this.quien) && !otros.contains(this.quien)) {
				otros.addFirst(this.quien); // Lo ha pedido por su nombre.
			}
		}
		buscados.forEach(id -> this.cartel(v, id, 0));
		otros.forEach(id -> this.cartel(v, id, 1));
		return v;
	}

	private static String juntos(IntUnaryOperator que) {
		return Arrays.stream(IMPORTES).map(que).mapToObj(String::valueOf).collect(Collectors.joining("/"));
	}

	/** @param sec 0, a quien ya se busca; 1, los demás conectados */
	private void cartel(VentanaDeMenu v, UUID id, int sec) {
		List<Object> m = new ArrayList<>(List.of("sec", sec, "pagado", SeBusca.pagado(id), "cobra", SeBusca.cobra(SeBusca.pagado(id))));
		String pagan = sec == 0 ? this.quienPaga(id) : null;
		if (pagan != null) {
			m.addAll(List.of("pagan", pagan, "dias", dias(id)));
		}
		if (id.equals(this.jugador.getUUID())) {
			m.addAll(List.of("yo", 1));
		}
		for (int k = 0; k < IMPORTES.length; k++) {
			int n = IMPORTES[k];
			String impide = SeBusca.impide(this.jugador, id, n);
			boolean faltan = impide != null && n > this.saldo() && impide.startsWith(leFaltan(this.jugador, n));
			m.addAll(List.of("a" + k, impide == null ? "ORO " + rotulo("Ofrecer", n) : faltan ? "GRIS " + leFaltan(this.jugador, n) : "GRIS Ahora no se puede"));
			if (impide != null && !faltan) {
				m.addAll(List.of("no" + k, impide));
			}
		}
		v.cosa(id.toString(), Parcelas.nombre(id), null, SeBusca.cabeza(id), VentanaDeMenu.marcas(m.toArray()), Arrays.stream(VentanaDeMenu.cada(IMPORTES.length, k -> this.ofrecer(id, IMPORTES[k]))).toList());
	}

	/** Quién paga y hasta cuándo: «La ofrecen Ana y 2 más. Caduca en 5 días.» O null si nadie. */
	private String quienPaga(UUID id) {
		List<SeBusca.Oferta> ofertas = Parcelas.cuenta(id).cartel == null ? List.of() : Parcelas.cuenta(id).cartel.ofertas;
		if (ofertas.isEmpty()) {
			return null;
		}
		List<String> pagan = new ArrayList<>(ofertas.stream().map(SeBusca.Oferta::de).filter(q -> !q.equals(this.jugador.getUUID())).map(Parcelas::nombre).distinct().toList());
		boolean suya = ofertas.stream().anyMatch(o -> o.de().equals(this.jugador.getUUID()));
		String verbo = suya ? pagan.isEmpty() ? "ofreces " : "ofrecéis " : pagan.size() > 1 ? "ofrecen " : "ofrece ";
		if (suya) {
			pagan.addFirst("tú");
		}
		return "La " + verbo + (pagan.size() > 2 ? pagan.getFirst() + " y " + (pagan.size() - 1) + " más" : String.join(" y ", pagan)) + ".";
	}

	private static long dias(UUID id) {
		return Parcelas.cuenta(id).cartel.ofertas.stream().mapToLong(o -> o.dia() + SeBusca.DIAS - Economia.hoy()).max().orElse(0);
	}

	// --- En Bedrock, con el mismo reparto que una tienda --------------------------------------------------------

	/** A quien se busca, con lo que se cobra por él; detrás, los demás conectados. En la ficha de cada uno se elige cuánto se ofrece. */
	@Override
	protected Aspecto aspecto(String frase) {
		if (!this.tactil) {
			return null;
		}
		List<UUID> buscados = SeBusca.buscados(), todos = new ArrayList<>(buscados);
		this.conectados().stream().map(ServerPlayer::getUUID).filter(id -> !buscados.contains(id)).forEach(todos::add);
		if (this.quien != null && !todos.contains(this.quien)) {
			todos.addFirst(this.quien); // Lo ha pedido por su nombre.
		}
		Aspecto l = Aspecto.taquilla(this.jugador, "busca", "Se busca", frase.isEmpty() ? this.saludo() : frase).sinNada("Ahora mismo no se busca a nadie", "ui/calvos/boton/busca");
		for (UUID id : todos) {
			int cobra = SeBusca.cobra(SeBusca.pagado(id));
			boolean yo = id.equals(this.jugador.getUUID());
			List<Component> que = new ArrayList<>();
			String pagan = this.quienPaga(id);
			if (pagan == null) {
				que.add(linea("&7Nadie ofrece todavía una recompensa."));
			} else {
				long dias = dias(id);
				que.add(linea("&7Recompensa: &e¤" + Texto.numero(cobra)));
				que.add(linea("&f" + pagan + (dias > 1 ? " Caduca en " + dias + " días." : dias == 1 ? " Caduca mañana." : " Caduca hoy.")));
			}
			que.add(linea(yo ? "&7Eres tú: ten cuidado fuera de la ciudad." : "&7Quien le gane un combate fuera de la ciudad cobra la recompensa."));
			l.articulo(cobra > 0 ? 'a' : 'i', cobra > 0 ? Texto.numero(cobra) : "", Parcelas.nombre(id), cobra > 0 ? "ui/calvos/boton/busca" : Formularios.imagen("player_head"), que, yo ? List.of() : this.ofertas(id), id.equals(this.quien));
		}
		return l;
	}

	/** Lo que se puede ofrecer. El primero, más ancho, dice qué hace; en los otros basta la cantidad. El que espera el segundo toque pasa a ser el primero. */
	private List<Aspecto.Toque> ofertas(UUID id) {
		int espera = this.seguro && id.equals(this.quien) ? this.importe : 0;
		List<Aspecto.Toque> l = new ArrayList<>();
		for (int n : Arrays.stream(IMPORTES).boxed().sorted(Comparator.comparing(n -> n != espera)).toList()) {
			boolean puede = SeBusca.impide(this.jugador, id, n) == null, confirma = n == espera;
			l.add(new Aspecto.Toque(!puede ? Aspecto.Papel.GRIS : confirma ? Aspecto.Papel.VERDE : l.isEmpty() ? Aspecto.Papel.ORO : Aspecto.Papel.AZUL, l.isEmpty() ? rotulo(confirma ? "Confirmar" : "Ofrecer", n) : "¤" + Texto.numero(n), () -> {
				this.quien = id;
				this.importe = n;
				this.seguro = puede && !confirma && n >= CARO;
				if (this.seguro) {
					this.contestar(Compras.quedaran(this.jugador, n) + " No se devuelven.");
				} else {
					this.ofrecer(id, n);
				}
			}));
		}
		return l;
	}

	private void ofrecer(UUID id, int n) {
		this.quien = id;
		String impide = SeBusca.impide(this.jugador, id, n);
		boolean bien = impide == null && SeBusca.ofrecer(this.jugador, id, n);
		this.sonar(bien);
		this.contestar(bien ? "Ya se busca a " + Parcelas.nombre(id) + ": ¤" + Texto.numero(SeBusca.cobra(SeBusca.pagado(id))) + " para quien gane el combate." : Objects.requireNonNullElse(impide, "Ahora no se puede."));
	}

	@Override
	protected void mirando(String clave) {
		try {
			this.quien = UUID.fromString(clave);
		} catch (IllegalArgumentException e) {
			this.quien = null;
		}
	}

	@Override
	protected String saludo() {
		return switch (this.pantalla) {
			case CARTELES -> SeBusca.buscados().isEmpty() ? "Ahora mismo no se busca a nadie." : "Gana el combate y cobra la recompensa.";
			case ELEGIR -> this.conectados().isEmpty() ? "Ahora mismo no hay nadie disponible." : "Elige a quién se busca.";
			case PAGAR -> "Elige cuánto ofreces.";
		};
	}

	private List<ServerPlayer> conectados() {
		return CalvosCraft.servidor().getPlayerList().getPlayers().stream()
			.filter(p -> p != this.jugador && Sesion.iniciada(p) && p.broadcastToPlayer(this.jugador) && Economia.veterano(p)).toList();
	}

	private int hojas() {
		return Math.max(1, switch (this.pantalla) {
			case CARTELES -> Math.ceilDiv(SeBusca.buscados().size(), this.buscados());
			case ELEGIR -> Math.ceilDiv(this.conectados().size(), this.caben());
			case PAGAR -> 1;
		});
	}

	private int buscados() {
		return this.entero() ? BUSCADOS : CARTELES;
	}

	/** Cuántos conectados se ven a la vez. */
	private int caben() {
		return this.entero() ? 10 : 8;
	}

	private <T> List<T> trozo(List<T> l, int caben) {
		return l.stream().skip((long) this.hoja * caben).limit(caben).toList();
	}

	private void ir(Pantalla p, UUID quien) {
		this.pasadas.push(new Pasada(this.pantalla, this.quien, this.hoja));
		this.ver(p, quien, 0);
	}

	private void ver(Pantalla p, UUID quien, int hoja) {
		this.pantalla = p;
		this.quien = quien;
		this.hoja = hoja;
		this.seguro = false;
		this.contestar(this.saludo());
	}

	@Override
	protected Runnable atras() {
		return this.pasadas.isEmpty() ? null : () -> {
			Pasada p = this.pasadas.pop();
			this.ver(p.pantalla, p.quien, p.hoja);
		};
	}

	private void elegir() {
		if (Antiguedad.cumple(this.jugador.getUUID())) {
			this.ir(Pantalla.ELEGIR, null);
		} else {
			this.sonar(false);
			this.contestar(SeBusca.nuevo(this.jugador));
		}
	}

	private Orden orden() {
		if (this.pantalla == Pantalla.CARTELES) {
			return new Orden("aceptar", "Ofrecer recompensa", Items.EMERALD, this::elegir);
		}
		if (this.pantalla == Pantalla.ELEGIR) {
			return this.nada(this.tactil ? "" : this.conectados().isEmpty() ? "Vuelve más tarde" : "Haz clic en alguien");
		}
		int n = this.importe;
		String nombre = Parcelas.nombre(this.quien), impide = SeBusca.impide(this.jugador, this.quien, n);
		if (impide != null) {
			return new Orden("dejar", "Ahora no se puede", Items.BARRIER, () -> {
				this.sonar(false);
				this.contestar(impide);
			});
		}
		return this.compra(Compras.rotulo("Pagar", n), n, "¿Pagar ¤" + n + "?", () -> {
			boolean bien = SeBusca.ofrecer(this.jugador, this.quien, n);
			this.sonar(bien);
			this.pasadas.clear();
			this.ver(Pantalla.CARTELES, null, 0);
			if (bien) {
				this.contestar("Ya se busca a " + nombre + ".");
			}
		});
	}

	// --- El dibujo --------------------------------------------------------------------------------------------

	private static String arte(String clave, int cual) {
		return LAMINA.datos.getAsJsonArray(clave).get(cual).getAsString();
	}

	/** @param mas lo que se le va a añadir */
	private void cartel(MutableComponent t, int columna, UUID id, int mas) {
		int x = 7 + 54 * columna;
		t.append(LAMINA.pieza(arte("cartel", columna))).append(LAMINA.centrar("busca_nombre", 6, x + 27, LAMINA.recortar(Parcelas.nombre(id), 6, 44), TINTA));
		t.append(LAMINA.centrar("busca_paga", 10.5, x + 31.6, String.valueOf(SeBusca.cobra(SeBusca.pagado(id) + mas)), SELLO));
	}

	/** Un jugador en una línea: su cabeza, su nombre y lo que se paga por él. @param letra la línea, contando las de los dos sitios */
	private void fila(MutableComponent t, String donde, int f, int letra, int lado, UUID id) {
		int paga = SeBusca.cobra(SeBusca.pagado(id));
		double x = 27 + 90 * lado;
		t.append(LAMINA.pieza(LAMINA.datos.getAsJsonArray(donde).get(f).getAsJsonArray().get(lado).getAsString()))
			.append(LAMINA.escribir("busca_ficha" + letra, 6, x, LAMINA.recortar(Parcelas.nombre(id), 6, 51), CLARO))
			.append(LAMINA.escribir("busca_cobra" + letra, 5.6, x, paga == 0 ? "Sin recompensa" : "¤" + Texto.numero(paga), paga == 0 ? SUAVE : ORO));
	}

	private void pasos(MutableComponent t) {
		t.append(Pie.rotulo("Cómo funciona", "")).append(Pie.ficha()).append(LAMINA.pieza(LAMINA.datos.get("pasos").getAsString()));
	}

	@Override
	protected int tono() {
		return Titulos.color("busca");
	}

	@Override
	protected Component titulo(String frase) {
		if (!PaqueteRecursos.tiene(this.jugador)) {
			return Texto.de("&0&lSe busca &8· &0¤" + Texto.numero(this.saldo()));
		}
		MutableComponent t = MenuMisiones.cabecera(this.jugador, "busca", "Se busca", frase);
		if (this.hojas() > 1) {
			t.append(LAMINA.pieza(LAMINA.datos.get("siguiente").getAsString()));
		}
		switch (this.pantalla) {
			case CARTELES -> {
				List<UUID> l = this.trozo(SeBusca.buscados(), this.buscados());
				for (int i = 0; i < CARTELES; i++) {
					if (i < l.size()) {
						this.cartel(t, i, l.get(i), 0);
					} else {
						t.append(LAMINA.pieza(arte("libre", i)));
					}
				}
				if (l.size() <= CARTELES) {
					this.pasos(t);
				} else {
					t.append(Pie.rotulo("También se buscan", ""));
					for (int i = CARTELES; i < l.size(); i++) {
						this.fila(t, "mas", (i - CARTELES) / 2, 5 + (i - CARTELES) / 2, i % 2 == 1 ? 0 : 1, l.get(i));
					}
				}
			}
			case ELEGIR -> {
				List<ServerPlayer> l = this.trozo(this.conectados(), this.caben());
				for (int i = 0; i < l.size(); i++) {
					this.fila(t, "ficha", i / 2, i / 2, i % 2, l.get(i).getUUID());
				}
				if (l.isEmpty()) {
					t.append(LAMINA.pieza(LAMINA.datos.get("nadie").getAsString())).append(LAMINA.centrar("busca_nadie", 7.4, 88, "Nadie disponible", CLARO)).append(LAMINA.centrar("busca_nadie0", 6.2, 88, "Vuelve cuando haya otros jugadores", SUAVE));
				}
				this.pasos(t);
			}
			case PAGAR -> {
				this.cartel(t, 0, this.quien, this.importe);
				t.append(LAMINA.pieza(LAMINA.datos.get("reparto").getAsString()));
				for (int i = 0; i < IMPORTES.length; i++) {
					boolean este = IMPORTES[i] == this.importe;
					t.append(LAMINA.pieza(LAMINA.datos.getAsJsonArray("importe").get(i).getAsJsonArray().get(este ? 1 : 0).getAsString()))
						.append(LAMINA.escribir("busca_importe" + i, 7, 76, String.valueOf(IMPORTES[i]), este ? ORO : CLARO));
					String cobra = "¤" + SeBusca.cobra(IMPORTES[i]);
					t.append(LAMINA.escribir("busca_importe" + i, 7, 163 - LAMINA.ancho(cobra, 7), cobra, este ? VERDE : SUAVE));
				}
				int ya = SeBusca.cobra(SeBusca.pagado(this.quien));
				t.append(LAMINA.centrar("busca_ya", 6.2, 116, ya == 0 ? "Todavía no tiene recompensa" : "Se suman a los ¤" + ya + " que ya tiene", SUAVE));
				this.pasos(t);
			}
		}
		return t.append(this.pie(this.orden()));
	}

	// --- Los botones ------------------------------------------------------------------------------------------

	private ItemStack cabeza(UUID id, String nombre, String... lineas) {
		ItemStack i = SeBusca.cabeza(id);
		i.set(DataComponents.ITEM_NAME, Texto.de(nombre));
		i.set(DataComponents.CUSTOM_NAME, linea(nombre));
		i.set(DataComponents.LORE, new ItemLore(Arrays.stream(lineas).<Component>map(Botonera::linea).toList()));
		return i;
	}

	private ItemStack buscado(UUID id) {
		int paga = SeBusca.cobra(SeBusca.pagado(id));
		return this.cabeza(id, "&e" + Parcelas.nombre(id), paga == 0 ? "&7Nadie paga todavía por su derrota" : "&fRecompensa: &e¤" + paga, "&7Gánale un combate fuera de la ciudad");
	}

	/** Un cartel entero es un botón, y dentro va la cabeza, en grande. */
	private void cartel(int columna, UUID id, boolean boton) {
		ItemStack i = this.buscado(id);
		if (boton) {
			this.boton(this.dibujado ? 9 + 3 * columna : 20 + 2 * columna, 3, this.entero() ? 5 : this.dibujado ? 4 : 1, i, q -> this.ir(Pantalla.PAGAR, id), 7.6 + 54 * columna, 34, 52.8, 91.2); // Por fuera del papel, que tiene las esquinas rectas.
			this.icono(19 + 3 * columna, con(i.copy(), "cabeza_grande"));
		} else if (this.dibujado) {
			i.set(DataComponents.ITEM_NAME, Marca.poner(Component.empty(), "rotulo"));
			this.getContainer().setItem(19 + 3 * columna, con(i, "cabeza_grande"));
		} else {
			this.getContainer().setItem(13, i);
		}
	}

	@Override
	protected void rellenar() {
		switch (this.pantalla) {
			case CARTELES -> {
				List<UUID> l = this.trozo(SeBusca.buscados(), this.buscados());
				for (int i = 0; i < CARTELES; i++) {
					if (i < l.size()) {
						this.cartel(i, l.get(i), true);
					} else if (this.dibujado) {
						this.boton(9 + 3 * i, 3, this.entero() ? 5 : 4, icono(Items.PAPER, "&eOfrecer recompensa", "&7Elige a quién y cuánto pagas"), q -> this.elegir(), 9.2 + 54 * i, 35.6, 49.6, 88);
					}
				}
				for (int i = CARTELES; i < l.size(); i++) {
					UUID id = l.get(i);
					int f = (i - CARTELES) / 2, lado = (i - CARTELES) % 2, n = FICHA + 9 * f + 5 * lado;
					ItemStack cara = this.buscado(id);
					this.boton(n, 4, 1, cara, q -> this.ir(Pantalla.PAGAR, id), 5 + 90 * lado, 139.8 + 18 * f, 76, 15.8);
					this.icono(n, cara);
				}
			}
			case ELEGIR -> {
				List<ServerPlayer> l = this.trozo(this.conectados(), this.caben());
				for (int i = 0; i < l.size(); i++) {
					UUID id = l.get(i).getUUID();
					ItemStack cara = this.buscado(id);
					int n = this.dibujado ? 9 + 9 * (i / 2) + 5 * (i % 2) : 10 + i + i / 7 * 2;
					this.boton(n, this.dibujado ? 4 : 1, 1, cara, q -> this.ir(Pantalla.PAGAR, id), 5 + 90 * (i % 2), 35.4 + 18 * (i / 2), 76, 15.8);
					this.icono(n, cara);
				}
			}
			case PAGAR -> {
				this.cartel(0, this.quien, false);
				for (int i = 0; i < IMPORTES.length; i++) {
					int n = IMPORTES[i];
					boolean este = n == this.importe;
					if (this.tactil && este) {
						// En la lista de Bedrock ya hay un botón para pagarlo.
						this.poner(14, icono(Items.GOLD_NUGGET, "&fOfreces &e¤" + n, "&7Quien gane cobra &e¤" + SeBusca.cobra(n)));
						continue;
					}
					this.boton(
						this.dibujado ? 21 + 9 * i : 29 + 2 * i, this.dibujado ? 6 : 1, 1,
						icono(este ? Items.RAW_GOLD : Items.GOLD_NUGGET, (este ? "&e&l" : "&f") + Compras.rotulo(this.tactil ? "Cambiar" : "Pagar", n), "&7Quien gane cobra &e¤" + SeBusca.cobra(n)),
						q -> {
							this.importe = n;
							this.seguro = false;
							this.contestar(this.saludo());
						},
						62, 53.4 + 18 * i, 108, 15.4
					);
				}
			}
		}
		if (this.hojas() > 1) {
			this.boton(this.dibujado ? 8 : 53, 1, 1, icono(Items.MAP, "&fVer más", "&7Página " + (this.hoja + 1) + " de " + this.hojas()), q -> {
				this.hoja = (this.hoja + 1) % this.hojas();
				this.contestar(this.saludo());
			}, 151, 18.4, 18, 12);
		}
		this.abajo(this::orden);
	}
}
