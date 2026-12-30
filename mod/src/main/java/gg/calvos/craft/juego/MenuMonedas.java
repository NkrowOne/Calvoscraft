package gg.calvos.craft.juego;

import gg.calvos.craft.PaqueteRecursos;
import gg.calvos.craft.juego.Recompensas.Premio;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;
import java.util.function.Consumer;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/**
 * «Mis monedas»: el saldo y en qué se puede gastar. El dibujo sale de herramientas/generar_menu_monedas.py; el fondo, la cabecera y los botones son los de las misiones.
 * Nada de lo que se vende aquí da ventaja en los combates.
 */
final class MenuMonedas extends Compras {
	private static final Lamina LAMINA = new Lamina("menu_monedas.json", "monedas_menu"), COMUN = MenuMisiones.LAMINA;
	private static final int BAUL = 2500;
	private static final int[] APORTES = {50, 200, 1000};

	private enum Pantalla {
		INICIO("Mis monedas"), BAUL("Baúl ampliado"), COLECCION("Mi colección"), OBRA("Estatua"), BUSCA("Se busca");

		final String nombre;

		Pantalla(String nombre) {
			this.nombre = nombre;
		}
	}

	private final UUID id;
	private Pantalla pantalla;
	/** La que se ve, y cuánto quiere aportar. */
	private Monumento obra;
	private int aporte = APORTES[0];

	private MenuMonedas(int id, Inventory inventario, ServerPlayer j, Pantalla pantalla, Monumento obra) {
		super(id, inventario, j);
		this.obra = obra;
		this.id = j.getUUID();
		this.pantalla = pantalla;
		this.colocar();
	}

	static void abrir(ServerPlayer j) {
		abrir(j, Pantalla.INICIO, Monumento.ultima());
	}

	static void obra(ServerPlayer j, Monumento m) {
		abrir(j, Pantalla.OBRA, m);
	}

	private static void abrir(ServerPlayer j, Pantalla p, Monumento obra) {
		// El título se pide antes de crear el cofre: lo escribe uno de prueba, que no se llega a abrir.
		MenuMonedas m = new MenuMonedas(0, j.getInventory(), j, p, obra);
		Botonera.mostrar(j, new SimpleMenuProvider((id, inventario, quien) -> new MenuMonedas(id, inventario, j, p, obra), m.titulo(m.saludo())), m.saludo());
	}

	// --- Qué toca en cada pantalla ------------------------------------------------------------------------

	@Override
	protected String saludo() {
		return switch (this.pantalla) {
			case INICIO -> "Elige en qué quieres gastarlas.";
			case BAUL -> Parcelas.cuenta(this.id).baul ? "Ya lo tienes ampliado. Ábrelo con /baul." : "El doble de espacio para tus objetos.";
			case OBRA -> this.obra.terminada() ? "La ciudad ha completado la obra." : this.obra.empezada() ? "Una estatua que levantamos entre todos." : "La próxima estatua de la ciudad.";
			default -> "";
		};
	}

	/** La obra anterior o la siguiente de las que se pueden ver, o null si no hay más. */
	private Monumento otra(int paso) {
		List<Monumento> l = Monumento.anunciadas();
		int i = l.indexOf(this.obra) + paso;
		return i < 0 || i >= l.size() ? null : l.get(i);
	}

	private String nombre() {
		return this.pantalla == Pantalla.OBRA ? this.obra.titular() : this.pantalla.nombre;
	}

	private void ir(Pantalla p) {
		if (p == Pantalla.COLECCION) {
			this.irse(MenuColeccion::abrir);
			return;
		}
		if (p == Pantalla.BUSCA) {
			this.irse(MenuSeBusca::abrir);
			return;
		}
		this.pantalla = p;
		this.seguro = false;
		this.contestar(this.saludo());
	}

	private Orden orden() {
		return switch (this.pantalla) {
			case BAUL -> Parcelas.cuenta(this.id).baul
				? new Orden("aceptar", "Abrir el baúl", Items.CHEST, () -> this.irse(j -> {
					if (Viajes.enCasa(j)) {
						Baul.abrir(j);
					}
				}))
				: this.compra("Ampliar por " + BAUL, BAUL, "¿Ampliar tu baúl por " + BAUL + " monedas?", () -> {
					if (Parcelas.pagar(this.id, BAUL, "Ampliación del baúl")) {
						Parcelas.cambiar(this.id, c -> c.baul = true);
						this.sonar(true);
					}
					this.contestar("Tu baúl ya tiene 108 huecos.");
				});
			case OBRA -> {
				Monumento m = this.obra;
				if (m.terminada()) {
					yield new Orden("aceptar", "Ver mis premios", Items.GOLD_BLOCK, this::premios);
				}
				if (!m.empezada()) {
					yield new Orden("aceptar", "Ver los premios", Items.CHEST, this::premios);
				}
				int n = Math.min(this.aporte, m.meta() - m.lleva());
				yield this.compra("Aportar " + n, n, "¿Aportar " + n + " monedas? No se devuelven.", () -> {
					int puestas = m.aportar(this.jugador, n);
					this.sonar(puestas > 0);
					this.contestar(puestas > 0 ? Recompensas.tras(this.jugador, m, puestas) : this.saludo());
				});
			}
			default -> null;
		};
	}

	private void premios() {
		MenuColeccion.obra(this.jugador, this.obra, null, true);
	}

	/** Lo que se lee a la derecha de cada línea del principio. */
	private String estado(Pantalla p) {
		Parcelas.Cuenta c = Parcelas.cuenta(this.id);
		return switch (p) {
			case BAUL -> c.baul ? "Ampliado" : BAUL + " monedas";
			case COLECCION -> "Títulos y entradas";
			case BUSCA -> {
				int n = SeBusca.buscados().size();
				yield n == 0 ? "Sin recompensas" : n == 1 ? "Una recompensa" : n + " recompensas";
			}
			default -> {
				Monumento m = Monumento.ultima();
				yield m.titular() + punto(m);
			}
		};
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

	static MutableComponent volver() {
		return LAMINA.pieza(arte("volver"));
	}

	@Override
	protected Component titulo(String frase) {
		if (!PaqueteRecursos.tiene(this.jugador)) {
			// El nombre de la obra no deja sitio para el saldo, que va en su icono.
			return Texto.de("&0&l" + this.nombre() + (this.pantalla == Pantalla.OBRA ? "" : " &8· &0" + Texto.numero(this.saldo()) + " monedas"));
		}
		MutableComponent t = MenuMisiones.cabecera(this.jugador, this.pantalla == Pantalla.BAUL ? "baul" : this.pantalla == Pantalla.OBRA ? "estatuas" : "monedas", this.nombre(), frase);
		if (this.pantalla == Pantalla.INICIO) {
			t.append(LAMINA.pieza(arte("inicio")));
			for (int i = 0; i < 4; i++) {
				String estado = this.estado(Pantalla.values()[i + 1]);
				t.append(LAMINA.escribir("moneda_fila" + i, 6.4, 158 - LAMINA.ancho(estado, 6.4), estado, i == 0 && !Parcelas.cuenta(this.id).baul ? ORO : SUAVE));
			}
			return t;
		}
		if (this.pantalla == Pantalla.BAUL) {
			t.append(LAMINA.pieza(arte("baul")));
		} else {
			this.dibujarObra(t);
		}
		return t.append(volver()).append(this.dibujar(this.orden()));
	}

	private void dibujarObra(MutableComponent t) {
		Monumento m = this.obra;
		boolean fin = m.terminada(), antes = !m.empezada();
		int lleno = fin ? 20 : antes ? 0 : Math.min(19, 20 * m.lleva() / m.meta());
		String arriba = fin ? "Obra terminada" : antes ? "Próximamente" : "Fase " + (m.fase() + 1) + " de " + Monumento.FASES;
		String medio = fin ? "Gracias a toda la ciudad" : antes ? "Empieza el " + m.fecha() : m.lleva() + " de " + m.meta() + " monedas";
		t.append(LAMINA.pieza(arte("obra"))).append(LAMINA.pieza(LAMINA.datos.getAsJsonObject("fases").getAsJsonArray(m.clave).get(antes ? Monumento.FASES : m.fase()).getAsString()))
			.append(LAMINA.pieza(arte("progreso", lleno)))
			.append(LAMINA.escribir("moneda_obra", 7.4, 62, arriba, CLARO)).append(LAMINA.escribir("moneda_obra0", 6, 62, medio, ORO));
		if (!antes) {
			t.append(LAMINA.escribir("moneda_obra1", 6, 62, "Tú has aportado " + Parcelas.aportado(this.id, m), CLARO));
		}
		for (int i = 0; i < 2; i++) {
			if (this.otra(i * 2 - 1) != null) {
				t.append(LAMINA.pieza(arte("flechas", i)));
			}
		}
		String premios = this.conseguidos();
		t.append(LAMINA.escribir("moneda_obra2", 6.4, 156 - LAMINA.ancho(premios, 6.4), premios, ORO));
		if (!fin && !antes) {
			for (int i = 0; i < APORTES.length; i++) {
				boolean este = APORTES[i] == this.aporte;
				t.append(LAMINA.pieza(arte("aportes", i, este ? 1 : 0)))
					.append(LAMINA.escribir("moneda_aporte", 7, Math.round(5.1 + 56.5 * i) + 21.5, String.valueOf(APORTES[i]), este ? ORO : CLARO));
			}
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
		switch (this.pantalla) {
			case INICIO -> {
				Item[] iconos = {Items.CHEST, Items.NAME_TAG, Items.GOLD_BLOCK, Items.WRITABLE_BOOK};
				String[] que = {"Dobla el espacio de tu baúl", "Un título junto a tu nombre y otra entrada para tus parcelas", "Aporta monedas a la obra de la ciudad", "Ofrece o cobra una recompensa por ganar a alguien"};
				for (int i = 0; i < 4; i++) {
					Pantalla p = Pantalla.values()[i + 1];
					var icono = icono(iconos[i], "&e" + p.nombre, "&7" + que[i], (p == Pantalla.BAUL && !Parcelas.cuenta(this.id).baul ? "&fPrecio: &e" : p == Pantalla.COLECCION ? "&e" : "&fAhora: &e") + this.estado(p));
					this.linea(i, this.tactil ? Formularios.dibujo(icono, new String[] {"", "neon", "calva/miniatura", ""}[i]) : icono, x -> this.ir(p));
				}
				this.boton(45, 9, 1, icono(Items.BOOK, "&aCómo conseguir monedas"), x -> this.irse(Ventanas::ganar), 5, 109.4, 166, 14.6);
				return;
			}
			case BAUL -> {
				if (!this.dibujado) {
					this.getContainer().setItem(22, icono(Items.CHEST, "&e108 huecos en tres páginas", "&7El baúl normal tiene 54"));
				}
			}
			case OBRA -> {
				Monumento m = this.obra;
				if (!this.dibujado) {
					List<String> l = new ArrayList<>(List.of("&f" + (m.terminada() ? "Obra terminada" : m.empezada() ? "Fase " + (m.fase() + 1) + " de " + Monumento.FASES : "Empieza el " + m.fecha())));
					if (m.empezada()) {
						if (!m.terminada()) {
							l.add("&e" + m.lleva() + " de " + m.meta() + " monedas");
						}
						l.add("&7Tú has aportado &f" + Parcelas.aportado(this.id, m));
					}
					l.add("&7Tienes &e" + Texto.numero(this.saldo()) + " monedas");
					this.getContainer().setItem(13, icono(Items.GOLD_BLOCK, "&6&l" + m.titular(), l.toArray(String[]::new)));
				}
				for (int i = 0; i < 2; i++) {
					Monumento otra = this.otra(i * 2 - 1);
					if (otra != null) {
						this.boton(this.dibujado ? 9 + 2 * i : 11 + 4 * i, 1, this.dibujado ? 3 : 1, icono(Items.ARROW, "&e" + otra.titular(), i == 0 ? "&7La obra anterior" : "&7La obra siguiente"), q -> {
							this.obra = otra;
							this.ir(Pantalla.OBRA);
						}, 10 + 34 * i, 56, 10, 10);
					}
				}
				for (int i = 0; i < APORTES.length && m.empezada() && !m.terminada(); i++) {
					int n = APORTES[i];
					this.boton(36 + i * 3, 3, 1, icono(n == this.aporte ? Items.RAW_GOLD : Items.GOLD_NUGGET, (n == this.aporte ? "&e&l" : "&f") + n + " monedas"), q -> {
						this.aporte = n;
						this.seguro = false;
						this.contestar(this.saludo());
					}, 5 + 56.5 * i, 90.4, 53, 14);
				}
				this.boton(30, 6, 1, icono(Items.CHEST, "&eMis premios", "&7Los que consigues al aportar", "&f" + this.conseguidos()), q -> this.premios(), 61.5, 72.6, 105, 13);
			}
			default -> {
			}
		}
		this.abajo(x -> this.ir(Pantalla.INICIO), this::orden);
	}

	/** Una línea entera del principio; sin dibujo, los cuatro iconos van repartidos. */
	private void linea(int i, ItemStack icono, Consumer<ServerPlayer> accion) {
		if (this.dibujado) {
			this.boton(9 + 9 * i, 9, 1, icono, accion);
			this.iconoDeLinea(9 + 9 * i, icono);
		} else {
			this.boton(19 + 2 * i, 1, 1, icono, accion);
		}
	}
}
