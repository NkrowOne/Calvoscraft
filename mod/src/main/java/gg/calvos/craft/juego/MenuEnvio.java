package gg.calvos.craft.juego;

import gg.calvos.craft.PaqueteRecursos;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.stream.IntStream;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.ItemLore;

/**
 * La caja en la que se prepara un paquete: seis casillas en las que se dejan objetos como en un cofre. Las que ocupan envíos anteriores a la misma persona se ven, pero no se tocan.
 * Nada sale del jugador hasta que pulsa «Enviar»; si cierra antes, todo vuelve a su inventario. El dibujo sale de herramientas/generar_menu_paquetes.py.
 */
final class MenuEnvio extends ChestMenu {
	private static final Lamina LAMINA = MenuBuzon.LAMINA;
	/** Las casillas de la caja, dentro del cofre. */
	private static final int[] CAJA = {21, 22, 23, 30, 31, 32};
	/** En un móvil, los cofres salen en filas de seis; en un ordenador con Bedrock, de nueve. Un cofre pequeño cabe entero en los dos, con las seis casillas seguidas y los dos botones debajo. */
	private static final int[] CAJA_TACTIL = {0, 1, 2, 3, 4, 5};
	private static final int HUECOS = 54, HUECOS_TACTIL = 27, VOLVER = 45, ENVIAR = 48, VOLVER_TACTIL = Botonera.plaza(HUECOS_TACTIL, 0), ENVIAR_TACTIL = Botonera.plaza(HUECOS_TACTIL, 1);
	private static final int CLARO = 0xFFFFFF, SUAVE = 0xA5B4D4;

	private final ServerPlayer jugador;
	private final UUID para;
	/** De dónde viene: su botón de salir vuelve allí. */
	private final Camino.Paso paso;
	/** Lo que se está preparando, casilla a casilla de las libres. */
	private final SimpleContainer dentro = new SimpleContainer(CAJA.length);
	/** Cuántas casillas ocupa ya lo enviado antes, y cuántas quedan para este paquete. */
	private final int antes, libres;
	private final boolean dibujado, tactil;
	private final int[] caja;
	/** Las casillas de todo el cofre: detrás van las del inventario. */
	private final int huecos;

	private MenuEnvio(int id, Inventory inventario, ServerPlayer j, UUID para, Camino.Paso paso) {
		super(Formularios.usa(j) ? MenuType.GENERIC_9x3 : MenuType.GENERIC_9x6, id, inventario, new SimpleContainer(Formularios.usa(j) ? HUECOS_TACTIL : HUECOS), Formularios.usa(j) ? 3 : 6);
		this.jugador = j;
		this.para = para;
		this.paso = paso;
		List<Paqueteria.Hueco> suyos = Paqueteria.suyos(j.getUUID(), para);
		this.antes = Math.min(CAJA.length, suyos.size());
		this.libres = Math.min(CAJA.length - this.antes, Paqueteria.caben(j.getUUID(), para));
		this.dibujado = dibujado(j);
		this.tactil = Formularios.usa(j);
		this.caja = this.tactil ? CAJA_TACTIL : CAJA;
		this.huecos = this.tactil ? HUECOS_TACTIL : HUECOS;
		for (int i = 0; i < this.huecos; i++) {
			Slot viejo = this.slots.get(i);
			int k = this.casilla(i);
			Slot s = k >= 0 ? new Slot(this.dentro, k, viejo.x, viejo.y) {
				@Override
				public boolean mayPlace(ItemStack que) {
					return !Paqueteria.personal(que);
				}
			} : new Slot(this.getContainer(), i, viejo.x, viejo.y) {
				@Override
				public boolean mayPlace(ItemStack que) {
					return false;
				}

				@Override
				public boolean mayPickup(Player quien) {
					return false;
				}
			};
			s.index = i;
			this.slots.set(i, s);
		}
		this.rellenar(suyos);
	}

	private static boolean dibujado(ServerPlayer j) {
		return PaqueteRecursos.tiene(j) && !Formularios.usa(j);
	}

	static void abrir(ServerPlayer j, UUID para) {
		Camino.Paso paso = Camino.menu(j, "Paquete", q -> abrir(q, para));
		j.openMenu(new SimpleMenuProvider((id, inventario, q) -> new MenuEnvio(id, inventario, j, para, paso), titulo(j, para, paso)));
	}

	private static String salida(Camino.Paso paso) {
		return paso.vuelve() ? "Volver" : "Cerrar";
	}

	private static Component titulo(ServerPlayer j, UUID para, Camino.Paso paso) {
		int suyos = Math.min(CAJA.length, Paqueteria.suyos(j.getUUID(), para).size()), caben = Paqueteria.caben(j.getUUID(), para), libres = Paqueteria.libres(para);
		String nombre = Parcelas.nombre(para);
		if (!dibujado(j)) {
			// El paquete de Bedrock lo reconoce por cómo empieza: herramientas/generar_contenedores_bedrock.py.
			return Texto.de(Formularios.usa(j) ? "&fPaquete para " + nombre + "\n&fIntroduce " + (caben == 1 ? "un objeto" : "hasta " + caben + " objetos") : "&0Paquete para " + nombre);
		}
		MutableComponent t = MenuMisiones.cabecera(j, Paqueteria.FIGURA, "Nuevo paquete", "Introduce " + (caben == 1 ? "un objeto" : "hasta " + caben + " objetos") + " y envíalo.")
			.append(LAMINA.pieza(LAMINA.datos.get("envio").getAsString()));
		for (int i = 0; i < CAJA.length; i++) {
			if (i < suyos || i >= suyos + caben) {
				t.append(LAMINA.pieza(LAMINA.datos.getAsJsonArray(i < suyos ? "enviadas" : "cerradas").get(i).getAsString()));
			}
		}
		String quien = "Para " + nombre;
		return t.append(LAMINA.centrar("paquetes_para", 8, 88, quien, CLARO))
			.append(LAMINA.centrar("paquetes_cuenta_envio", 10, 32, suyos + " de " + Paqueteria.POR_REMITENTE, CLARO))
			.append(LAMINA.centrar("paquetes_cuenta_envio", 10, 144, libres + " de " + Paqueteria.BUZON, CLARO))
			.append(MenuMisiones.inventario()).append(Pie.salir(false, paso.vuelve(), Titulos.color(Paqueteria.FIGURA))).append(Pie.principal(false, Pie.ACEPTAR, "Enviar paquete"));
	}

	/** Cuál de las casillas de este paquete es ese hueco del cofre, o -1. */
	private int casilla(int hueco) {
		int k = IntStream.range(0, CAJA.length).filter(i -> this.caja[i] == hueco).findFirst().orElse(-1);
		return k >= this.antes && k < this.antes + this.libres ? k - this.antes : -1;
	}

	private void rellenar(List<Paqueteria.Hueco> suyos) {
		ItemStack hueco = Botonera.cerrada(this.jugador);
		// También con el dibujo, aunque no se vean: el juego colocaría un instante en ellos lo que se manda a la caja con mayúsculas.
		for (int i = 0; i < this.huecos; i++) {
			if (this.casilla(i) < 0) {
				this.getContainer().setItem(i, this.dibujado ? Botonera.con(hueco.copy(), "nada") : hueco.copy());
			}
		}
		for (int i = 0; i < CAJA.length; i++) {
			if (i < this.antes) {
				Paqueteria.Hueco h = suyos.get(i);
				ItemStack que = h.objeto().ver().copy();
				List<Component> l = new ArrayList<>(que.getOrDefault(DataComponents.LORE, ItemLore.EMPTY).lines());
				l.add(Botonera.linea("&eYa enviado, sin recoger"));
				l.add(Botonera.linea("&7Paquete " + h.paquete().numero + " · " + Administradores.hace(h.paquete().enviado)));
				que.set(DataComponents.LORE, new ItemLore(l));
				this.getContainer().setItem(this.caja[i], que);
			} else if (i >= this.antes + this.libres) {
				ItemStack no = Botonera.icono(Items.BARRIER, "&fSin sitio", "&7Su buzón está lleno");
				this.getContainer().setItem(this.caja[i], this.dibujado ? Botonera.con(no, "nada") : no);
			}
		}
		if (this.tactil) {
			this.getContainer().setItem(VOLVER_TACTIL, Botonera.enCofre(Items.ARROW, salida(this.paso), false));
			this.getContainer().setItem(ENVIAR_TACTIL, Botonera.enCofre(Items.DYE.pick(DyeColor.LIME), "Enviar paquete", true));
			return;
		}
		if (!this.dibujado) {
			this.getContainer().setItem(4, Botonera.icono(Items.CHEST, "&fPara &e" + Parcelas.nombre(this.para), "&7Tus huecos ocupados: &f" + this.antes + " de " + Paqueteria.POR_REMITENTE, "&7Libres en su buzón: &f" + Paqueteria.libres(this.para) + " de " + Paqueteria.BUZON));
		}
		this.boton(VOLVER, 3, 5, 53, Botonera.icono(Items.ARROW, "&f" + salida(this.paso), "&7Tus objetos vuelven a tu inventario"));
		this.boton(ENVIAR, 6, 61.5, 109.5, Botonera.icono(Items.DYE.pick(DyeColor.LIME), "&f&lEnviar paquete", "&7Para " + Parcelas.nombre(this.para)));
	}

	private void boton(int hueco, int ancho, double x, double w, ItemStack icono) {
		if (!this.dibujado) {
			this.getContainer().setItem(this.centro(hueco, ancho), icono);
			return;
		}
		for (int c = 0; c < ancho; c++) {
			this.getContainer().setItem(hueco + c, Botonera.marcar(Botonera.con(icono.copy(), "nada"), hueco, x, 110, w, 14.6));
		}
	}

	private boolean pulsado(int hueco, int desde, int ancho) {
		return this.dibujado ? hueco >= desde && hueco < desde + ancho : hueco == this.centro(desde, ancho);
	}

	/** Dónde va un botón que se ve como un objeto. */
	private int centro(int desde, int ancho) {
		return !this.tactil ? desde + ancho / 2 : desde == VOLVER ? VOLVER_TACTIL : ENVIAR_TACTIL;
	}

	@Override
	public void clicked(int hueco, int raton, ContainerInput tipo, Player quien) {
		if (hueco < 0 || hueco >= this.huecos || this.casilla(hueco) >= 0) {
			if (tipo == ContainerInput.PICKUP && hueco >= 0 && hueco < this.huecos && Paqueteria.personal(this.getCarried()) || tipo == ContainerInput.QUICK_MOVE && hueco >= this.huecos && Paqueteria.personal(this.slots.get(hueco).getItem())) {
				this.decir("&c" + Paqueteria.PERSONAL);
				return;
			}
			super.clicked(hueco, raton, tipo, quien);
			return;
		}
		if (tipo == ContainerInput.PICKUP && this.getCarried().isEmpty()) {
			if (this.pulsado(hueco, VOLVER, 3)) {
				this.jugador.closeContainer();
				Camino.volver(this.jugador, this.paso);
				return;
			}
			if (this.pulsado(hueco, ENVIAR, 6)) {
				this.enviar();
				return;
			}
		}
		this.sendAllDataToRemote();
	}

	private void enviar() {
		List<ItemStack> cosas = IntStream.range(0, this.dentro.getContainerSize()).mapToObj(this.dentro::getItem).filter(i -> !i.isEmpty()).toList();
		if (cosas.isEmpty()) {
			this.decir("&fIntroduce al menos un objeto en la caja.");
			return;
		}
		if (!this.stillValid(this.jugador)) {
			this.jugador.closeContainer();
			return;
		}
		String error = Paqueteria.enviar(this.jugador, this.para, cosas);
		if (error != null) {
			this.decir("&c" + error);
			return;
		}
		// Ya está en el buzón: aquí no puede quedar nada que vuelva al cerrar.
		this.dentro.clearContent();
		Mercado.asentar(this.jugador);
		this.jugador.closeContainer();
		this.jugador.level().playSound(null, this.jugador.blockPosition(), SoundEvents.VILLAGER_YES, SoundSource.PLAYERS, 0.6F, 1.1F);
		this.jugador.sendSystemMessage(
			Texto.aviso("&aPaquete " + Paqueteria.ultimo() + " enviado a " + Parcelas.nombre(this.para) + ": &f" + Paqueteria.objetos(cosas.size()) + ". ").append(Texto.boton("&e[Ver mis envíos]", "/paquetes envios", "&7Sabrás si lo ha recogido"))
		);
	}

	private void decir(String frase) {
		this.sendAllDataToRemote();
		this.jugador.sendSystemMessage(Texto.aviso(frase));
		this.jugador.level().playSound(null, this.jugador.blockPosition(), SoundEvents.VILLAGER_NO, SoundSource.PLAYERS, 0.6F, 1);
	}

	/** Lo que hay en la caja y en el cursor, otra vez al inventario; lo que ya no quepa, al baúl. */
	void devolver() {
		List<ItemStack> vuelve = new ArrayList<>(this.dentro.removeAllItems());
		vuelve.add(this.getCarried());
		this.setCarried(ItemStack.EMPTY);
		for (ItemStack i : vuelve) {
			if (!i.isEmpty()) {
				Baul.entregar(this.jugador, i);
			}
		}
	}

	@Override
	public void removed(Player quien) {
		this.devolver();
		super.removed(quien);
	}

	@Override
	public boolean stillValid(Player j) {
		return Proteccion.ciudad(j) && !Obra.activa(this.jugador);
	}

	@Override
	public boolean canDragTo(Slot s) {
		return s.index >= this.huecos || this.casilla(s.index) >= 0;
	}

	@Override
	public boolean canTakeItemForPickAll(ItemStack que, Slot s) {
		return this.canDragTo(s);
	}

	/** Con mayúsculas: del inventario a la caja y al revés. */
	@Override
	public ItemStack quickMoveStack(Player quien, int hueco) {
		Slot s = this.slots.get(hueco);
		if (!s.hasItem() || !this.canDragTo(s)) {
			return ItemStack.EMPTY;
		}
		ItemStack que = s.getItem();
		if (hueco < this.huecos) {
			this.moveItemStackTo(que, this.huecos, this.slots.size(), true);
		} else if (!Paqueteria.personal(que)) {
			for (int c : this.caja) {
				if (this.casilla(c) >= 0 && !que.isEmpty()) {
					this.moveItemStackTo(que, c, c + 1, false);
				}
			}
		}
		s.setByPlayer(que.isEmpty() ? ItemStack.EMPTY : que);
		return ItemStack.EMPTY;
	}
}
