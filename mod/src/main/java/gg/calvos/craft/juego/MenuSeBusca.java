package gg.calvos.craft.juego;

import gg.calvos.craft.CalvosCraft;
import gg.calvos.craft.Marca;
import gg.calvos.craft.PaqueteRecursos;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.ItemLore;

/** Los carteles de «Se busca» y cómo poner uno. El dibujo sale de herramientas/generar_menu_se_busca.py. */
final class MenuSeBusca extends Compras {
	private static final Lamina LAMINA = new Lamina("menu_se_busca.json", "busca_menu"), COMUN = MenuMisiones.LAMINA;
	private static final int TINTA = 0x4A2A14, SELLO = 0x9E2B25;
	private static final int[] IMPORTES = {50, 200, 500};
	private static final int CARTELES = 3, CONECTADOS = 8;

	private enum Pantalla {
		CARTELES, ELEGIR, PAGAR
	}

	private Pantalla pantalla = Pantalla.CARTELES;
	private int hoja, importe = IMPORTES[0];
	/** A quién se busca, en la pantalla de pagar. */
	private UUID quien;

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
		MenuSeBusca m = new MenuSeBusca(0, j.getInventory(), j, quien);
		mostrar(j, new SimpleMenuProvider((id, inventario, q) -> new MenuSeBusca(id, inventario, j, quien), m.titulo(m.saludo())), m.saludo());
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
			case CARTELES -> Math.ceilDiv(SeBusca.buscados().size(), CARTELES);
			case ELEGIR -> Math.ceilDiv(this.conectados().size(), CONECTADOS);
			case PAGAR -> 1;
		});
	}

	private <T> List<T> trozo(List<T> l, int caben) {
		return l.stream().skip((long) this.hoja * caben).limit(caben).toList();
	}

	private void ir(Pantalla p, UUID quien) {
		this.pantalla = p;
		this.quien = quien;
		this.hoja = 0;
		this.seguro = false;
		this.contestar(this.saludo());
	}

	private Orden orden() {
		if (this.pantalla == Pantalla.CARTELES) {
			return new Orden("aceptar", "Ofrecer recompensa", Items.EMERALD, () -> this.ir(Pantalla.ELEGIR, null));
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
		return this.compra("Pagar " + n, n, "¿Pagar " + n + " monedas?", () -> {
			boolean bien = SeBusca.ofrecer(this.jugador, this.quien, n);
			this.sonar(bien);
			this.ir(Pantalla.CARTELES, null);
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
		t.append(LAMINA.pieza(arte("cartel", columna))).append(LAMINA.centrar("busca_nombre", 6, x + 27, MenuColeccion.recortar(Parcelas.nombre(id), 6, 44), TINTA));
		t.append(LAMINA.centrar("busca_paga", 9, x + 32, String.valueOf(SeBusca.cobra(SeBusca.pagado(id) + mas)), SELLO));
	}

	@Override
	protected Component titulo(String frase) {
		if (!PaqueteRecursos.tiene(this.jugador)) {
			return Texto.de("&0&lSe busca &8· &0" + Texto.numero(this.saldo()) + " monedas");
		}
		MutableComponent t = MenuMisiones.cabecera(this.jugador, 10, frase).append(COMUN.escribir("mision_grande", 13, 10, "Se busca", CLARO));
		if (this.hojas() > 1) {
			t.append(LAMINA.pieza(LAMINA.datos.get("siguiente").getAsString()));
		}
		switch (this.pantalla) {
			case CARTELES -> {
				List<UUID> l = this.trozo(SeBusca.buscados(), CARTELES);
				for (int i = 0; i < CARTELES; i++) {
					if (i < l.size()) {
						this.cartel(t, i, l.get(i), 0);
					} else {
						t.append(LAMINA.pieza(arte("libre", i)));
					}
				}
			}
			case ELEGIR -> {
				List<ServerPlayer> l = this.trozo(this.conectados(), CONECTADOS);
				for (int i = 0; i < l.size(); i++) {
					String nombre = Parcelas.nombre(l.get(i).getUUID());
					t.append(LAMINA.pieza(LAMINA.datos.getAsJsonArray("ficha").get(i / 2).getAsJsonArray().get(i % 2).getAsString()))
						.append(LAMINA.escribir("busca_ficha" + i / 2, 5.8, 27 + i % 2 * 90, MenuColeccion.recortar(nombre, 5.8, 52), CLARO));
				}
			}
			case PAGAR -> {
				this.cartel(t, 0, this.quien, this.importe);
				t.append(LAMINA.pieza(LAMINA.datos.get("reparto").getAsString()));
				for (int i = 0; i < IMPORTES.length; i++) {
					boolean este = IMPORTES[i] == this.importe;
					t.append(LAMINA.pieza(LAMINA.datos.getAsJsonArray("importe").get(i).getAsJsonArray().get(este ? 1 : 0).getAsString()))
						.append(LAMINA.escribir("busca_importe" + i, 7, 76, String.valueOf(IMPORTES[i]), este ? ORO : CLARO));
					String cobra = String.valueOf(SeBusca.cobra(IMPORTES[i]));
					t.append(LAMINA.escribir("busca_importe" + i, 7, 163 - LAMINA.ancho(cobra, 7), cobra, este ? VERDE : SUAVE));
				}
			}
		}
		return t.append(MenuMonedas.volver()).append(this.dibujar(this.orden()));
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
		return this.cabeza(id, "&e" + Parcelas.nombre(id), paga == 0 ? "&7Nadie paga todavía por su derrota" : "&fRecompensa: &e" + paga + " monedas", "&7Gánale un combate fuera de la ciudad");
	}

	/** Un cartel entero es un botón, y dentro va la cabeza, en grande. */
	private void cartel(int columna, UUID id, boolean boton) {
		ItemStack i = this.buscado(id);
		if (boton) {
			this.boton(this.dibujado ? 9 + 3 * columna : 20 + 2 * columna, 3, this.dibujado ? 4 : 1, i, q -> this.ir(Pantalla.PAGAR, id), 9.6 + 54 * columna, 36.8, 48.8, 68.4);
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
				List<UUID> l = this.trozo(SeBusca.buscados(), CARTELES);
				for (int i = 0; i < CARTELES; i++) {
					if (i < l.size()) {
						this.cartel(i, l.get(i), true);
					} else if (this.dibujado) {
						this.boton(9 + 3 * i, 3, 4, icono(Items.PAPER, "&eOfrecer recompensa", "&7Elige a quién y cuánto pagas"), q -> this.ir(Pantalla.ELEGIR, null), 9.6 + 54 * i, 36.8, 48.8, 68.4);
					}
				}
			}
			case ELEGIR -> {
				List<ServerPlayer> l = this.trozo(this.conectados(), CONECTADOS);
				for (int i = 0; i < l.size(); i++) {
					UUID id = l.get(i).getUUID();
					ItemStack cara = this.buscado(id);
					int n = this.dibujado ? 9 + 9 * (i / 2) + 5 * (i % 2) : 10 + i + i / 7 * 2;
					this.boton(n, this.dibujado ? 4 : 1, 1, cara, q -> this.ir(Pantalla.PAGAR, id), 5.6 + 90 * (i % 2), 35.6 + 18 * (i / 2), 75, 15.8);
					this.icono(n, cara);
				}
			}
			case PAGAR -> {
				this.cartel(0, this.quien, false);
				for (int i = 0; i < IMPORTES.length; i++) {
					int n = IMPORTES[i];
					boolean este = n == this.importe;
					this.boton(
						this.dibujado ? 21 + 9 * i : 29 + 2 * i, this.dibujado ? 6 : 1, 1,
						icono(este ? Items.RAW_GOLD : Items.GOLD_NUGGET, (este ? "&e&l" : "&f") + "Pagar " + n + " monedas", "&7Quien gane cobra &e" + SeBusca.cobra(n)),
						q -> {
							this.importe = n;
							this.seguro = false;
							this.contestar(this.saludo());
						},
						62, 53.6 + 18 * i, 108, 15.4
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
		this.abajo(q -> {
			if (this.pantalla == Pantalla.CARTELES) {
				this.irse(MenuMonedas::abrir);
			} else {
				this.ir(Pantalla.CARTELES, null);
			}
		}, this::orden);
	}
}
