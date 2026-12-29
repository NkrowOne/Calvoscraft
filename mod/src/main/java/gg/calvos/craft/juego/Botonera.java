package gg.calvos.craft.juego;

import gg.calvos.craft.CalvosCraft;
import gg.calvos.craft.PaqueteRecursos;
import java.util.Arrays;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.function.Consumer;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundOpenScreenPacket;
import net.minecraft.network.protocol.game.ClientboundSoundPacket;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemAttributeModifiers;
import net.minecraft.world.item.component.ItemLore;
import net.minecraft.world.item.component.TooltipDisplay;
import net.minecraft.world.phys.Vec3;

/**
 * Un cofre cuyos objetos son botones, así que funciona con Minecraft sin mods.
 * Con los gráficos del servidor el cofre se tapa con un dibujo ({@link Lamina}); sin ellos se ven iconos normales.
 */
abstract class Botonera extends ChestMenu {
	protected static final int HUECOS = 54;
	/** A esta distancia de donde se abrió, dejan de atender. */
	private static final double LEJOS = 6;
	/** Donde cae el ratón al abrir el menú: ahí no sale la descripción, que taparía medio menú nada más verlo. */
	private static final int RATON = 49;

	protected final Map<Integer, Consumer<ServerPlayer>> acciones = new HashMap<>();
	protected final ServerPlayer jugador;
	private final Vec3 sitio;
	protected boolean dibujado;

	Botonera(int id, Inventory inventario, ServerPlayer j) {
		super(MenuType.GENERIC_9x6, id, inventario, new SimpleContainer(HUECOS), 6);
		this.jugador = j;
		this.sitio = j.position();
	}

	/** Pone los botones según cómo estén las cosas ahora. */
	protected abstract void rellenar();

	protected abstract Component titulo(String frase);

	/** Quién lo dice, para quien no ve el dibujo. */
	protected abstract void decir(String frase);

	protected final void colocar() {
		this.dibujado = PaqueteRecursos.tiene(this.jugador);
		this.acciones.clear();
		this.getContainer().clearContent();
		this.rellenar();
	}

	static ItemStack icono(Item item, String nombre, String... lineas) {
		ItemStack i = new ItemStack(item);
		i.set(DataComponents.ITEM_NAME, Texto.de(nombre));
		i.set(DataComponents.LORE, new ItemLore(Arrays.stream(lineas).<Component>map(Botonera::linea).toList()));
		i.set(DataComponents.ATTRIBUTE_MODIFIERS, ItemAttributeModifiers.EMPTY);
		return i;
	}

	static Component linea(String texto) {
		return Texto.de(texto).withStyle(s -> s.withItalic(false));
	}

	static ItemStack con(ItemStack i, String modelo) {
		i.set(DataComponents.ITEM_MODEL, Identifier.fromNamespaceAndPath(CalvosCraft.ID, modelo));
		return i;
	}

	/** Botón de varias casillas. Con dibujo, todas responden y no tapan nada; sin él, el icono va solo en la del medio. */
	protected final void boton(int hueco, int ancho, int alto, ItemStack icono, Consumer<ServerPlayer> accion) {
		for (int f = 0; f < alto; f++) {
			for (int c = 0; c < ancho; c++) {
				boolean medio = f == 0 && c == ancho / 2;
				if (this.dibujado || medio) {
					int n = hueco + f * 9 + c;
					ItemStack puesto = this.dibujado ? con(icono.copy(), "nada") : icono;
					if (this.dibujado && n == RATON) {
						puesto.set(DataComponents.TOOLTIP_DISPLAY, new TooltipDisplay(true, new LinkedHashSet<>()));
					}
					this.getContainer().setItem(n, puesto);
					this.acciones.put(n, accion);
				}
			}
		}
	}

	/** Se queda abierto y contesta en la cabecera. */
	protected final void contestar(String frase) {
		this.colocar();
		this.jugador.connection.send(new ClientboundOpenScreenPacket(this.containerId, this.getType(), this.titulo(frase)));
		this.sendAllDataToRemote();
		if (!this.dibujado) {
			this.decir(frase);
		}
	}

	protected final void irse(Consumer<ServerPlayer> accion) {
		this.jugador.closeContainer();
		accion.accept(this.jugador);
	}

	@Override
	public boolean stillValid(Player quien) {
		return quien.position().distanceToSqr(this.sitio) < LEJOS * LEJOS;
	}

	/** Lo que pasa al hacer clic en algo del inventario propio. @return si era un botón */
	protected Consumer<ServerPlayer> propio(int hueco) {
		return null;
	}

	/** Nada se puede coger ni meter: todo clic es un botón o no es nada. */
	@Override
	public void clicked(int hueco, int raton, ContainerInput tipo, Player quien) {
		Consumer<ServerPlayer> accion = hueco >= HUECOS ? this.propio(hueco) : this.acciones.get(hueco);
		if (accion != null && tipo == ContainerInput.PICKUP) {
			Vec3 p = this.jugador.position();
			this.jugador.connection.send(new ClientboundSoundPacket(SoundEvents.UI_BUTTON_CLICK, SoundSource.MASTER, p.x, p.y, p.z, 0.3F, 1.1F, 0));
			accion.accept(this.jugador);
		} else {
			this.sendAllDataToRemote();
		}
	}

	@Override
	public ItemStack quickMoveStack(Player quien, int hueco) {
		return ItemStack.EMPTY;
	}
}
