package gg.calvos.craft.juego;

import gg.calvos.craft.PaqueteRecursos;
import gg.calvos.craft.juego.Caprichos.Capricho;
import gg.calvos.craft.juego.Caprichos.Clase;
import gg.calvos.craft.juego.Recompensas.Premio;
import gg.calvos.craft.juego.Recompensas.Rareza;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;
import java.util.function.Consumer;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/**
 * «Tus monedas»: el saldo y en qué se puede gastar. El dibujo sale de herramientas/generar_menu_monedas.py; el fondo, la cabecera y los botones son los de las misiones.
 * Nada de lo que se vende aquí da ventaja en los combates.
 */
final class MenuMonedas extends Botonera {
	private static final Lamina LAMINA = new Lamina("menu_monedas.json", "monedas_menu"), COMUN = MenuMisiones.LAMINA;
	private static final int CLARO = 0xFFFFFF, SUAVE = 0xA5B4D4, VERDE = 0x7FE09A, ORO = 0xFFD66E, TINTA = 0x3E2608, TINTE = 0xB8862A;
	private static final int BAUL = 2500;
	/** A partir de aquí, un segundo clic para confirmarlo. */
	private static final int CARO = 200;
	private static final int[] APORTES = {50, 200, 1000};

	private enum Pantalla {
		INICIO("Tus monedas"), BAUL("Baúl ampliado"), ENTRADA("Entrada"), TITULO("Título"), OBRA("Estatua"), PREMIOS("Tus premios");

		final String nombre;

		Pantalla(String nombre) {
			this.nombre = nombre;
		}
	}

	/** Lo que hace el botón de abajo a la derecha. @param dibujo su color: aceptar, entregar o dejar */
	private record Orden(String dibujo, String texto, Item icono, Runnable accion) {
	}

	private final UUID id;
	private Pantalla pantalla;
	/** Lo que tiene marcado en un catálogo, y cuánto quiere aportar a la obra. */
	private Capricho elegido;
	private Monumento obra;
	private Premio premio;
	private int aporte = APORTES[0];
	/** Ya ha hecho un clic en comprar. */
	private boolean seguro;

	private MenuMonedas(int id, Inventory inventario, ServerPlayer j, Pantalla pantalla, Monumento obra, Premio premio) {
		super(id, inventario, j);
		this.obra = obra;
		this.premio = premio;
		this.id = j.getUUID();
		this.pantalla = pantalla;
		this.elegido = this.deEntrada();
		this.colocar();
	}

	static void abrir(ServerPlayer j) {
		abrir(j, Pantalla.INICIO, Monumento.ultima(), Premio.TITULO);
	}

	static void obra(ServerPlayer j, Monumento m) {
		abrir(j, Pantalla.OBRA, m, Premio.TITULO);
	}

	static void premios(ServerPlayer j) {
		abrir(j, Pantalla.PREMIOS, Monumento.actual(), Premio.TITULO);
	}

	static void miniatura(ServerPlayer j, Monumento m) {
		abrir(j, Pantalla.PREMIOS, m, Premio.MINIATURA);
	}

	private static void abrir(ServerPlayer j, Pantalla p, Monumento obra, Premio premio) {
		// El título se pide antes de crear el cofre: lo escribe uno de prueba, que no se llega a abrir.
		MenuMonedas m = new MenuMonedas(0, j.getInventory(), j, p, obra, premio);
		Botonera.mostrar(j, new SimpleMenuProvider((id, inventario, quien) -> new MenuMonedas(id, inventario, j, p, obra, premio), m.titulo(m.saludo())), m.saludo());
	}

	// --- Qué toca en cada pantalla ------------------------------------------------------------------------

	private Clase clase() {
		return this.pantalla == Pantalla.ENTRADA ? Clase.ENTRADA : this.pantalla == Pantalla.TITULO ? Clase.TITULO : null;
	}

	private Capricho deEntrada() {
		return this.clase() == null ? null : this.clase().puesto(this.id);
	}

	private int saldo() {
		return Parcelas.cuenta(this.id).monedas;
	}

	private String saludo() {
		return switch (this.pantalla) {
			case INICIO -> "Elige en qué quieres gastarlas.";
			case BAUL -> Parcelas.cuenta(this.id).baul ? "Ya lo tienes ampliado. Ábrelo con /baul." : "El doble de espacio para tus objetos.";
			case ENTRADA -> "Cambia la entrada de todas tus parcelas.";
			case TITULO -> "Se muestra junto a tu nombre en el chat.";
			case OBRA -> this.obra.terminada() ? "La ciudad ha completado la obra." : this.obra.empezada() ? "Una estatua que levantamos entre todos." : "La próxima estatua de la ciudad.";
			case PREMIOS -> this.premio.que(this.obra);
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
		this.pantalla = p;
		this.elegido = this.deEntrada();
		this.seguro = false;
		this.contestar(this.saludo());
	}

	private void sonar(boolean bien) {
		this.jugador.level().playSound(null, this.jugador.blockPosition(), bien ? SoundEvents.PLAYER_LEVELUP : SoundEvents.VILLAGER_NO, SoundSource.PLAYERS, 0.6F, bien ? 1.3F : 1);
	}

	/** Comprueba el saldo y pide el segundo clic si es caro. */
	private Orden compra(String texto, int precio, String pregunta, Runnable hacer) {
		int falta = precio - this.saldo();
		if (falta > 0) {
			return new Orden("dejar", "Te faltan " + falta, Items.BARRIER, () -> {
				this.sonar(false);
				this.contestar("Te faltan " + falta + " monedas.");
			});
		}
		if (precio < CARO || this.seguro) {
			return new Orden(this.seguro ? "entregar" : "aceptar", this.seguro ? "Confirmar" : texto, Items.EMERALD, () -> {
				this.seguro = false;
				hacer.run();
			});
		}
		return new Orden("aceptar", texto, Items.GOLD_INGOT, () -> {
			this.seguro = true;
			this.contestar(pregunta);
		});
	}

	private Orden orden() {
		return switch (this.pantalla) {
			case INICIO -> null;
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
			case ENTRADA, TITULO -> this.deCatalogo();
			case OBRA -> {
				Monumento m = this.obra;
				if (m.terminada()) {
					yield new Orden("aceptar", "Ver mis premios", Items.GOLD_BLOCK, () -> this.ir(Pantalla.PREMIOS));
				}
				if (!m.empezada()) {
					yield new Orden("aceptar", "Ver los premios", Items.CHEST, () -> this.ir(Pantalla.PREMIOS));
				}
				int n = Math.min(this.aporte, m.meta() - m.lleva());
				yield this.compra("Aportar " + n, n, "¿Aportar " + n + " monedas? No se devuelven.", () -> {
					int puestas = m.aportar(this.jugador, n);
					this.sonar(puestas > 0);
					this.contestar(puestas > 0 ? Recompensas.tras(this.jugador, m, puestas) : this.saludo());
				});
			}
			case PREMIOS -> this.dePremio();
		};
	}

	private Orden dejar(String texto) {
		return new Orden("dejar", texto, Items.BARRIER, () -> this.contestar(this.saludo()));
	}

	private Orden dePremio() {
		Premio p = this.premio;
		Monumento m = this.obra;
		if (!Recompensas.tiene(this.id, m, p)) {
			int puesto = Recompensas.puesto(this.id, m);
			return this.dejar(!m.empezada() ? "Desde el " + m.fecha() : p.precio > 0 && m.terminada() ? "La obra ha terminado" : p.precio > 0 ? "Aporta " + (p.precio - Parcelas.aportado(this.id, m)) + " más"
				: puesto == 0 ? "No has aportado" : "Tu puesto: " + puesto + ".º");
		}
		return switch (p) {
			case TITULO -> {
				boolean puesto = m.titulo.equals(Clase.TITULO.puesto(this.id));
				yield new Orden(puesto ? "dejar" : "aceptar", puesto ? "Quitar el título" : "Usar este título", puesto ? Items.BARRIER : Items.EMERALD, () -> {
					Clase.TITULO.poner(this.id, puesto ? null : m.titulo);
					this.contestar(puesto ? "Tu nombre se muestra sin título." : "Tu título es ahora «" + m.titulo.nombre() + "».");
				});
			}
			case MINIATURA -> Parcelas.de(this.id).isEmpty() ? this.dejar("Necesitas una parcela")
				: new Orden("aceptar", Miniaturas.puesta(this.id, m) == null ? "Colocar en mi parcela" : "Mover o guardar", Items.EMERALD, () -> this.irse(j -> {
					if (Viajes.enCasa(j)) {
						Miniaturas.colocar(j, m);
					}
				}));
			case FIGURA -> this.dejar("Tu puesto: " + Recompensas.puesto(this.id, m) + ".º");
			default -> Recompensas.lleva(this.jugador, m, p) ? this.dejar("Ya lo llevas encima") : Obra.activa(this.jugador) ? this.dejar("Sal del modo creativo")
				: new Orden("aceptar", "Recoger", Items.EMERALD, () -> {
					Baul.entregar(this.jugador, Recompensas.objeto(this.jugador, m, p));
					this.sonar(true);
					this.contestar("Lo tienes en tu inventario. Si lo pierdes, puedes recogerlo aquí otra vez.");
				});
		};
	}

	private Orden deCatalogo() {
		Clase c = this.clase();
		boolean entrada = c == Clase.ENTRADA;
		Capricho x = this.elegido;
		if (x == null) {
			return new Orden("dejar", entrada ? "Elige un estilo" : "Elige un título", Items.PAPER, () -> this.contestar(this.saludo()));
		}
		if (x.equals(c.puesto(this.id))) {
			return new Orden("dejar", entrada ? "Usar la clásica" : "Quitar el título", Items.BARRIER, () -> {
				c.poner(this.id, null);
				this.elegido = null;
				this.contestar(entrada ? "Has vuelto a la entrada clásica." : "Tu nombre se muestra sin título.");
			});
		}
		String puesto = entrada ? "Tus parcelas ya tienen la entrada " + x.nombre() + "." : "Tu título es ahora «" + x.nombre() + "».";
		if (c.tiene(this.id, x)) {
			return new Orden("aceptar", entrada ? "Usar esta entrada" : "Usar este título", Items.EMERALD, () -> {
				c.poner(this.id, x);
				this.contestar(puesto);
			});
		}
		return this.compra("Comprar por " + x.precio(), x.precio(), "¿Comprar «" + x.nombre() + "» por " + x.precio() + " monedas?", () -> {
			boolean bien = c.comprar(this.id, x);
			this.sonar(bien);
			this.contestar(bien ? entrada && Parcelas.de(this.id).isEmpty() ? "Comprada. La verás en tu primera parcela." : puesto : this.saludo());
		});
	}

	/** Lo que se lee a la derecha de cada línea del principio. */
	private String estado(Pantalla p) {
		Parcelas.Cuenta c = Parcelas.cuenta(this.id);
		return switch (p) {
			case BAUL -> c.baul ? "Ampliado" : BAUL + " monedas";
			case ENTRADA -> Clase.ENTRADA.puesto(this.id) == null ? "Clásica" : Clase.ENTRADA.puesto(this.id).nombre();
			case TITULO -> Clase.TITULO.puesto(this.id) == null ? "Sin título" : Clase.TITULO.puesto(this.id).nombre();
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

	@Override
	protected Component titulo(String frase) {
		if (!PaqueteRecursos.tiene(this.jugador)) {
			// El nombre de la obra no deja sitio para el saldo, que va en su icono.
			return Texto.de("&0&l" + this.nombre() + (this.pantalla == Pantalla.OBRA ? "" : " &8· &0" + this.saldo() + " monedas"));
		}
		MutableComponent t = MenuMisiones.cabecera(this.jugador, TINTE, 10, frase).append(COMUN.escribir("mision_grande", 13, 10, this.nombre(), CLARO));
		if (this.pantalla == Pantalla.INICIO) {
			t.append(LAMINA.pieza(arte("inicio")));
			for (int i = 0; i < 4; i++) {
				String estado = this.estado(Pantalla.values()[i + 1]);
				t.append(LAMINA.escribir("moneda_fila" + i, 6.4, 158 - LAMINA.ancho(estado, 6.4), estado, SUAVE));
			}
			return t;
		}
		switch (this.pantalla) {
			case BAUL -> t.append(LAMINA.pieza(arte("baul")));
			case OBRA -> this.dibujarObra(t);
			case PREMIOS -> this.dibujarPremios(t);
			default -> this.dibujarCatalogo(t);
		}
		Orden o = this.orden();
		return t.append(LAMINA.pieza(arte("volver")))
			.append(COMUN.pieza(COMUN.datos.getAsJsonObject("botones").get(o.dibujo).getAsString()))
			.append(COMUN.centrar("mision_boton", 8, 116.2, o.texto, o.dibujo.equals("dejar") ? SUAVE : TINTA));
	}

	private void dibujarCatalogo(MutableComponent t) {
		Clase c = this.clase();
		for (int i = 0; i < c.lista.size(); i++) {
			Capricho x = c.lista.get(i);
			int f = i / 3, izquierda = (int) Math.round(5.1 + 56.5 * (i % 3));
			boolean suyo = c.tiene(this.id, x);
			t.append(LAMINA.pieza(arte("casillas", i, x.equals(this.elegido) ? 1 : x.equals(c.puesto(this.id)) ? 3 : 0)))
				.append(LAMINA.pieza(arte("sellos", i, suyo ? 1 : 0)));
			if (c == Clase.ENTRADA) {
				t.append(LAMINA.pieza(LAMINA.datos.getAsJsonObject("entradas").get(x.clave()).getAsString()))
					.append(LAMINA.escribir("moneda_nombre" + f, 6.4, izquierda + 4, x.nombre(), CLARO));
				if (!suyo) {
					String precio = String.valueOf(x.precio());
					t.append(LAMINA.escribir("moneda_nombre" + f, 6.4, izquierda + 49 - LAMINA.ancho(precio, 6.4), precio, ORO));
				}
			} else {
				t.append(LAMINA.centrar("moneda_titulo" + f, 6.4, izquierda + 26.5, x.nombre(), x.color()));
				String pie = suyo ? x.equals(c.puesto(this.id)) ? "Lo llevas" : "Tuyo" : x.precio() + " monedas";
				t.append(LAMINA.centrar("moneda_nombre" + f, 6.4, izquierda + 26.5, pie, suyo ? VERDE : ORO));
			}
		}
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

	private void dibujarPremios(MutableComponent t) {
		for (Premio p : Premio.values()) {
			int i = p.ordinal(), f = i / 3, izquierda = (int) Math.round(5.1 + 56.5 * (i % 3));
			boolean suyo = Recompensas.tiene(this.id, this.obra, p);
			t.append(LAMINA.pieza(arte("casillas", i, p == this.premio ? 1 : 0))).append(LAMINA.pieza(LAMINA.datos.getAsJsonObject("premios").getAsJsonArray(this.obra.clave).get(i).getAsString()))
				.append(LAMINA.pieza(arte("sellos", i, suyo ? 1 : p.precio > 0 ? 0 : p.rareza == Rareza.RARO ? 2 : 3)));
			t.append(LAMINA.escribir("moneda_nombre" + f, 6.4, izquierda + 4, p.nombre(this.obra), p.rareza.color));
			if (p.puestos > 0 || !suyo) {
				// Lo que hace falta: las monedas o el puesto.
				String pide = p.puestos > 0 ? "1.º-" + p.puestos + ".º" : String.valueOf(p.precio);
				t.append(LAMINA.escribir("moneda_precio" + f, 5.6, izquierda + 4, pide, ORO));
			}
		}
	}

	@Override
	protected void decir(String frase) {
		this.jugador.sendSystemMessage(Texto.aviso("&f" + frase));
	}

	/** En Bedrock, lo de confirmar va arriba: al elegir algo, la lista vuelve al principio. */
	@Override
	protected int primero() {
		return this.pantalla == Pantalla.INICIO ? -1 : 51;
	}

	// --- Los botones --------------------------------------------------------------------------------------

	@Override
	protected void rellenar() {
		switch (this.pantalla) {
			case INICIO -> {
				Item[] iconos = {Items.CHEST, Items.OAK_FENCE_GATE, Items.NAME_TAG, Items.GOLD_BLOCK};
				String[] que = {"Dobla el espacio de tu baúl", "Cambia la entrada de tus parcelas", "Un título junto a tu nombre en el chat", "Aporta monedas a la obra de la ciudad"};
				for (int i = 0; i < 4; i++) {
					Pantalla p = Pantalla.values()[i + 1];
					this.linea(i, icono(iconos[i], "&e" + p.nombre, "&7" + que[i], "&fAhora: &e" + this.estado(p)), x -> this.ir(p));
				}
				this.boton(45, 9, 1, icono(Items.BOOK, "&aCómo conseguir monedas"), x -> this.irse(Ventanas::ganar));
				return;
			}
			case BAUL -> {
				if (!this.dibujado) {
					this.getContainer().setItem(22, icono(Items.CHEST, "&e108 huecos en tres páginas", "&7El baúl normal tiene 54"));
				}
			}
			case ENTRADA, TITULO -> {
				Clase c = this.clase();
				Item[] iconos = {Items.FLOWERING_AZALEA, Items.GLASS, Items.RED_NETHER_BRICKS, Items.STONE_BRICKS, Items.SEA_LANTERN, Items.GOLD_BLOCK};
				for (int i = 0; i < c.lista.size(); i++) {
					Capricho x = c.lista.get(i);
					String nota = x.equals(c.puesto(this.id)) ? "&aEn uso" : c.tiene(this.id, x) ? "&aComprado" : "&e" + x.precio() + " monedas";
					ItemStack icono = icono(c == Clase.ENTRADA ? iconos[i] : Items.NAME_TAG, (x.equals(this.elegido) ? "&e&l" : "&f") + x.nombre(), nota);
					this.boton(9 + i % 3 * 3 + i / 3 * 18, 3, 2, icono, q -> {
						this.elegido = x;
						this.seguro = false;
						this.contestar(this.saludo());
					});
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
					l.add("&7Tienes &e" + this.saldo() + " monedas");
					this.getContainer().setItem(13, icono(Items.GOLD_BLOCK, "&6&l" + m.titular(), l.toArray(String[]::new)));
				}
				for (int i = 0; i < 2; i++) {
					Monumento otra = this.otra(i * 2 - 1);
					if (otra != null) {
						this.boton(this.dibujado ? 9 + 2 * i : 11 + 4 * i, 1, this.dibujado ? 3 : 1, icono(Items.ARROW, "&e" + otra.titular(), i == 0 ? "&7La obra anterior" : "&7La obra siguiente"), q -> {
							this.obra = otra;
							this.ir(Pantalla.OBRA);
						});
					}
				}
				for (int i = 0; i < APORTES.length && m.empezada() && !m.terminada(); i++) {
					int n = APORTES[i];
					this.boton(36 + i * 3, 3, 1, icono(n == this.aporte ? Items.RAW_GOLD : Items.GOLD_NUGGET, (n == this.aporte ? "&e&l" : "&f") + n + " monedas"), q -> {
						this.aporte = n;
						this.seguro = false;
						this.contestar(this.saludo());
					});
				}
				this.boton(30, 6, 1, icono(Items.CHEST, "&eTus premios", "&7Los que consigues al aportar", "&f" + this.conseguidos()), q -> this.ir(Pantalla.PREMIOS));
			}
			case PREMIOS -> {
				for (Premio p : Premio.values()) {
					int i = p.ordinal();
					String nota = Recompensas.tiene(this.id, this.obra, p) ? "&aConseguido" : p.precio > 0 ? "&eAl aportar " + p.precio + " monedas" : "&eDel 1.º al " + p.puestos + ".º al terminar la obra";
					this.boton(9 + i % 3 * 3 + i / 3 * 18, 3, 2, icono(p.icono(this.obra), p.rareza.letra + (p == this.premio ? "&l" : "") + p.nombre(this.obra), nota), q -> {
						this.premio = p;
						this.contestar(this.saludo());
					});
				}
			}
		}
		this.boton(45, 3, 1, icono(Items.ARROW, "&fVolver"), x -> this.ir(this.pantalla == Pantalla.PREMIOS ? Pantalla.OBRA : Pantalla.INICIO));
		Orden o = this.orden();
		if (this.tactil && o.icono == Items.PAPER) {
			return; // «Elige uno»: en una lista ya se ve.
		}
		this.boton(48, 6, 1, icono(o.dibujo.equals("dejar") ? o.icono : Items.DYE.pick(DyeColor.LIME), "&f&l" + o.texto), x -> o.accion.run());
	}

	/** Una línea entera del principio; sin dibujo, los cuatro iconos van repartidos. */
	private void linea(int i, ItemStack icono, Consumer<ServerPlayer> accion) {
		if (this.dibujado) {
			this.boton(9 + 9 * i, 9, 1, icono, accion);
		} else {
			this.boton(19 + 2 * i, 1, 1, icono, accion);
		}
	}
}
