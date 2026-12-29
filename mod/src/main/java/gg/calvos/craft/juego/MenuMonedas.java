package gg.calvos.craft.juego;

import gg.calvos.craft.PaqueteRecursos;
import gg.calvos.craft.juego.Caprichos.Capricho;
import gg.calvos.craft.juego.Caprichos.Clase;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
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
		INICIO("Tus monedas"), BAUL("Baúl ampliado"), ENTRADA("Entrada"), TITULO("Título"), OBRA("Gran Calva");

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
	private int aporte = APORTES[0];
	/** Ya ha hecho un clic en comprar. */
	private boolean seguro;

	private MenuMonedas(int id, Inventory inventario, ServerPlayer j, Pantalla pantalla) {
		super(id, inventario, j);
		this.id = j.getUUID();
		this.pantalla = pantalla;
		this.elegido = this.deEntrada();
		this.colocar();
	}

	static void abrir(ServerPlayer j) {
		abrir(j, Pantalla.INICIO);
	}

	static void obra(ServerPlayer j) {
		abrir(j, Pantalla.OBRA);
	}

	private static void abrir(ServerPlayer j, Pantalla p) {
		// El título se pide antes de crear el cofre: lo escribe uno de prueba, que no se llega a abrir.
		MenuMonedas m = new MenuMonedas(0, j.getInventory(), j, p);
		j.openMenu(new SimpleMenuProvider((id, inventario, quien) -> new MenuMonedas(id, inventario, j, p), m.titulo(m.saludo())));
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
			case TITULO -> "Se muestra delante de tu nombre en el chat.";
			case OBRA -> Monumento.terminada() ? "La ciudad ha completado la obra." : "Una estatua que levantamos entre todos.";
		};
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
				if (Monumento.terminada()) {
					yield new Orden("dejar", "Obra terminada", Items.GOLD_BLOCK, () -> this.contestar(this.saludo()));
				}
				int n = Math.min(this.aporte, Monumento.meta() - Monumento.lleva());
				yield this.compra("Aportar " + n, n, "¿Aportar " + n + " monedas? No se devuelven.", () -> {
					int puestas = Monumento.aportar(this.jugador, n);
					this.sonar(puestas > 0);
					this.contestar(puestas > 0 ? "Has aportado " + puestas + " monedas. ¡Gracias!" : this.saludo());
				});
			}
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
				this.contestar(entrada ? "Tus parcelas vuelven a tener la entrada clásica." : "Tu nombre se muestra sin título.");
			});
		}
		String puesto = entrada ? "Tus parcelas ya tienen la entrada " + x.nombre() + "." : "Tu título es ahora «" + x.nombre() + "».";
		if (c.tiene(this.id, x)) {
			return new Orden("aceptar", entrada ? "Usar esta entrada" : "Usar este título", Items.EMERALD, () -> {
				c.poner(this.id, x);
				this.contestar(puesto);
			});
		}
		return this.compra("Comprar por " + x.precio(), x.precio(), "¿Comprar " + (entrada ? "la entrada " + x.nombre() : "el título «" + x.nombre() + "»") + " por " + x.precio() + " monedas?", () -> {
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
			default -> Monumento.terminada() ? "Terminada" : "Fase " + (Monumento.fase() + 1) + " de " + Monumento.FASES;
		};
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
			return Texto.de("&0&l" + this.pantalla.nombre + " &8· &0" + this.saldo() + " monedas");
		}
		MutableComponent t = MenuMisiones.cabecera(this.jugador, TINTE, 10, frase).append(COMUN.escribir("mision_grande", 13, 10, this.pantalla.nombre, CLARO));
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
		boolean fin = Monumento.terminada();
		int lleno = fin ? 20 : Math.min(19, 20 * Monumento.lleva() / Monumento.meta());
		t.append(LAMINA.pieza(arte("obra"))).append(LAMINA.pieza(arte("fases", Monumento.fase()))).append(LAMINA.pieza(arte("progreso", lleno)))
			.append(LAMINA.escribir("moneda_obra", 7.4, 62, fin ? "Obra terminada" : "Fase " + (Monumento.fase() + 1) + " de " + Monumento.FASES, CLARO))
			.append(LAMINA.escribir("moneda_obra0", 6, 62, fin ? "Gracias a toda la ciudad" : Monumento.lleva() + " de " + Monumento.meta() + " monedas", ORO))
			.append(LAMINA.escribir("moneda_obra1", 6, 62, "Tú has aportado " + Parcelas.cuenta(this.id).aportado, CLARO));
		List<Map.Entry<UUID, Integer>> l = Parcelas.mecenas(2);
		t.append(LAMINA.escribir("moneda_obra2", 6, 62, l.isEmpty() ? "Los nombres de quienes más" : "1. " + corto(l.get(0)), SUAVE))
			.append(LAMINA.escribir("moneda_obra3", 6, 62, l.isEmpty() ? "aporten saldrán en la placa" : l.size() < 2 ? "" : "2. " + corto(l.get(1)), SUAVE));
		if (!fin) {
			for (int i = 0; i < APORTES.length; i++) {
				boolean este = APORTES[i] == this.aporte;
				t.append(LAMINA.pieza(arte("aportes", i, este ? 1 : 0)))
					.append(LAMINA.escribir("moneda_aporte", 7, Math.round(5.1 + 56.5 * i) + 21.5, String.valueOf(APORTES[i]), este ? ORO : CLARO));
			}
		}
	}

	private static String corto(Map.Entry<UUID, Integer> e) {
		return Parcelas.nombre(e.getKey()) + " · " + e.getValue();
	}

	@Override
	protected void decir(String frase) {
		this.jugador.sendSystemMessage(Texto.aviso("&f" + frase));
	}

	// --- Los botones --------------------------------------------------------------------------------------

	@Override
	protected void rellenar() {
		switch (this.pantalla) {
			case INICIO -> {
				Item[] iconos = {Items.CHEST, Items.OAK_FENCE_GATE, Items.NAME_TAG, Items.GOLD_BLOCK};
				String[] que = {"Dobla el espacio de tu baúl", "Cambia la entrada de tus parcelas", "Un título delante de tu nombre en el chat", "Aporta monedas al monumento de la ciudad"};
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
				if (!this.dibujado) {
					List<String> l = new ArrayList<>(List.of("&f" + this.estado(Pantalla.OBRA), "&7Tú has aportado &f" + Parcelas.cuenta(this.id).aportado));
					if (!Monumento.terminada()) {
						l.add(1, "&e" + Monumento.lleva() + " de " + Monumento.meta() + " monedas");
					}
					this.getContainer().setItem(13, icono(Items.GOLD_BLOCK, "&6&lLa Gran Calva", l.toArray(String[]::new)));
				}
				for (int i = 0; i < APORTES.length && !Monumento.terminada(); i++) {
					int n = APORTES[i];
					this.boton(36 + i * 3, 3, 1, icono(n == this.aporte ? Items.RAW_GOLD : Items.GOLD_NUGGET, (n == this.aporte ? "&e&l" : "&f") + n + " monedas"), q -> {
						this.aporte = n;
						this.seguro = false;
						this.contestar(this.saludo());
					});
				}
			}
		}
		this.boton(45, 3, 1, icono(Items.ARROW, "&fVolver"), x -> this.ir(Pantalla.INICIO));
		Orden o = this.orden();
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
