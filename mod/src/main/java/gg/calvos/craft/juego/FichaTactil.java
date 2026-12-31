package gg.calvos.craft.juego;

import java.util.List;
import java.util.function.Consumer;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.ItemLore;

/**
 * En Bedrock, la ficha de un artículo: ocupa el formulario entero, con lo que en Java se lee debajo de los estantes y al pasar por encima del objeto, y sus botones.
 *
 * @param que lo que se explica debajo del nombre
 * @param boton lo que dice el de comprar o vender, en verde si no trae otro color; o null si ahora no se puede
 * @param precio lo que pide confirmación si es caro, o 0
 */
record FichaTactil(ItemStack ver, String nombre, List<Component> que, String boton, int precio, Runnable hacer) {
	/** Lo que cabe de la descripción de un objeto sin que haya que bajar a buscar el botón. */
	private static final int LINEAS = 12;

	/** Lo que Java enseña al pasar por encima: encantamientos, efectos, daño, protección y lo que lleva dentro. */
	static List<Component> detalles(ServerPlayer j, ItemStack i) {
		List<Component> l = i.getTooltipLines(Item.TooltipContext.of(j.level()), j, TooltipFlag.NORMAL).stream().skip(1).filter(c -> !Formularios.sinColor(Formularios.texto(j, c)).isBlank()).toList();
		return l.size() <= LINEAS ? l : l.subList(0, LINEAS);
	}

	/** Si hay que tocar dos veces. Si no le llega, basta una para saberlo. */
	private boolean cara() {
		return this.precio >= Compras.CARO && !this.boton.startsWith("&");
	}

	/**
	 * La pone en el menú, en lugar de la sección.
	 *
	 * @param confirmar si ya se ha tocado una vez el botón de algo caro
	 * @param preguntar lo que se hace la primera vez
	 */
	void colocar(Botonera b, boolean confirmar, Runnable preguntar, Consumer<ServerPlayer> volver) {
		ItemStack texto = new ItemStack(Items.PAPER);
		texto.set(DataComponents.CUSTOM_NAME, Botonera.linea("&e" + this.nombre));
		texto.set(DataComponents.LORE, new ItemLore(this.que));
		b.poner(0, texto);
		if (this.boton != null) {
			boolean pregunta = this.cara() && !confirmar;
			// Con el dibujo del artículo: en el texto de un formulario no cabe ninguno.
			ItemStack i = this.ver.copyWithCount(1);
			i.remove(DataComponents.LORE);
			i.set(DataComponents.CUSTOM_NAME, Botonera.linea(this.boton.startsWith("&") ? this.boton : "&a&l" + (this.cara() && confirmar ? "Confirmar por ¤" + Texto.numero(this.precio) : this.boton)));
			b.boton(1, 1, 1, i, x -> (pregunta ? preguntar : this.hacer).run());
		}
		b.boton(2, 1, 1, Botonera.icono(Items.ARROW, "&fVolver"), volver);
	}

	/** Los huecos que faltan para que quepa, o null si cabe. */
	static Component sitio(ServerPlayer j, int huecos) {
		int hay = (int) j.getInventory().getNonEquipmentItems().stream().filter(ItemStack::isEmpty).count();
		return hay >= huecos ? null : Botonera.linea(huecos == 1 ? "&cNo te queda ningún hueco libre en el inventario." : "&cNecesitas " + huecos + " huecos libres en el inventario y tienes " + hay + ".");
	}

	/** «Precio: ¤40», en rojo si no le llega. */
	static Component precio(ServerPlayer j, int precio) {
		return Botonera.linea("&fPrecio: " + (Parcelas.cuenta(j.getUUID()).monedas >= precio ? "&e" : "&c") + "¤" + Texto.numero(precio));
	}

	/** Lo que dice el botón de comprar: el precio o lo que le falta. */
	static String comprar(ServerPlayer j, int precio) {
		return Parcelas.cuenta(j.getUUID()).monedas < precio ? "&7" + Compras.leFaltan(j, precio) : "Comprar por ¤" + Texto.numero(precio);
	}
}
