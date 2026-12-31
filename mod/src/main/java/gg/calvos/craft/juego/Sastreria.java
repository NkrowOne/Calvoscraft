package gg.calvos.craft.juego;

import gg.calvos.craft.ciudad.Vecinos;
import java.util.List;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/** La tienda de la abuela Pura: las mochilas, un estante por tamaño. Al elegir una se abre {@link MenuMochila}. El toldo y los estantes son los de todos los puestos (herramientas/puesto.py). */
final class Sastreria {
	static final String CLAVE = "sastreria", QUIEN = "pura";

	private Sastreria() {
	}

	static void abrir(ServerPlayer j) {
		String frase = Vecinos.fraseTienda(j, CLAVE);
		abrir(j, frase.isEmpty() ? "Elige la que más te guste." : frase);
	}

	static void volver(ServerPlayer j) {
		abrir(j, "Elige la que más te guste.");
	}

	private static void abrir(ServerPlayer j, String frase) {
		if (!Sesion.iniciada(j) || Obra.impideVender(j)) {
			return;
		}
		Mostrador.visto(j, CLAVE);
		Tienda m = new Tienda(0, j.getInventory(), j);
		Botonera.mostrar(j, new SimpleMenuProvider((id, inventario, quien) -> new Tienda(id, inventario, j), m.titulo(frase)), frase);
	}

	private static final class Tienda extends Botonera {
		Tienda(int id, Inventory inventario, ServerPlayer j) {
			super(id, inventario, j);
			this.colocar();
		}

		private int tengo() {
			return Parcelas.cuenta(this.jugador.getUUID()).monedas;
		}

		@Override
		protected Component titulo(String frase) {
			if (!this.dibujado) {
				return Texto.de("&5&lSastrería &8· &0" + Texto.numero(this.tengo()) + " monedas");
			}
			MutableComponent t = Toldo.cabecera(this.jugador, CLAVE, "Sastrería", frase).append(MenuMochila.rotulo("Mochilas en tres estilos y doce colores"));
			Toldo.estantes(t, CLAVE, true);
			for (int n = 0; n < 24; n++) {
				int precio = MenuMochila.precio(n / 8);
				Toldo.precio(t, n / 8, 1 + n % 8, precio, this.tengo() >= precio);
			}
			return t;
		}

		@Override
		protected void decir(String frase) {
			this.jugador.sendSystemMessage(Chat.vecino(QUIEN, frase));
		}

		/** El estilo y el color se eligen después; en Bedrock, donde esto es una lista, basta con una de cada tamaño. */
		@Override
		protected void rellenar() {
			for (int f = 0; f < Mochila.HUECOS.length; f++) {
				int hueco = Toldo.PRIMERO + f * Toldo.PASO, precio = MenuMochila.precio(f);
				this.rotuloFila(hueco, Items.CHEST, "&fMochilas de " + Mochila.HUECOS[f] + " huecos");
				for (int n = 0; n < (this.tactil ? 1 : 8); n++) {
					Mochila.Aspecto a = MenuMochila.muestra(f, n);
					ItemStack i = this.tactil ? Mochila.crear(a) : icono(Items.PAPER, "&f" + Mochila.crear(a).getHoverName().getString(), "&7" + Mochila.ESTILOS.get(a.estilo()) + ", " + a.color() + " · " + a.huecos() + " huecos");
					this.muestra(hueco + 1 + n, Mochila.expuesta(i, a, this.dibujado), List.of((this.tengo() >= precio ? "&e" : "&c") + Texto.numero(precio) + " monedas", this.tactil ? "&7Toca para elegir estilo y color" : "&7Haz clic para elegir estilo, tamaño y color"), x -> this.irse(q -> MenuMochila.abrir(q, a)));
				}
			}
		}
	}
}
