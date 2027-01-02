package gg.calvos.craft.juego;

import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;

/**
 * En Bedrock, un artículo del Mercado o de la Armería: lo que en Java se lee debajo de los estantes y al pasar por encima del objeto, y su botón.
 *
 * @param que lo que se explica debajo del nombre
 * @param boton lo que dice el de comprar o vender, en gris si no le llega; o null si ahora no se puede
 * @param precio lo que pide confirmación si es caro, o 0
 * @param estado lo que lleva en el estante en lugar del precio, o null (ver {@link Aspecto#articulo})
 */
record FichaTactil(ItemStack ver, String nombre, List<Component> que, String boton, int precio, String estado, Runnable hacer) {
	/** Lo que cabe de la descripción de un objeto sin que haya que bajar a buscar el botón. */
	private static final int LINEAS = 12;
	/** «7 Daño de ataque», como lo escribe el juego. */
	private static final Pattern CIFRA = Pattern.compile("^([+-]?\\d[\\d.,]*%?) (\\p{L}.*)$");

	/** Lo que Java enseña al pasar por encima: encantamientos, efectos, daño, protección y lo que lleva dentro. Sin «Tintado», que lo pone el juego a cuanto tiene color, también de fábrica. */
	static List<Component> detalles(ServerPlayer j, ItemStack i) {
		List<Component> l = i.getTooltipLines(Item.TooltipContext.of(j.level()), j, TooltipFlag.NORMAL).stream().skip(1)
			.filter(c -> !(c.getContents() instanceof TranslatableContents t && t.getKey().equals("item.dyed")) && !Formularios.sinColor(Formularios.texto(j, c)).isBlank()).toList();
		return l.size() <= LINEAS ? l : l.subList(0, LINEAS);
	}

	/** Lo mismo en una frase, sin decir en qué mano o dónde se lleva puesto: «Filo V, Irrompibilidad III». O vacía. */
	static String hace(ServerPlayer j, ItemStack i) {
		String t = detalles(j, i).stream().map(c -> Formularios.sinColor(Formularios.texto(j, c)).strip()).filter(r -> !r.endsWith(":"))
			.map(r -> CIFRA.matcher(r).replaceFirst(m -> m.group(2).toLowerCase(Locale.ROOT).replace(" de ataque", "") + ": " + m.group(1).replace('.', ','))).collect(Collectors.joining(", "));
		return t.isEmpty() ? t : Character.toUpperCase(t.charAt(0)) + t.substring(1) + (t.endsWith(".") ? "" : ".");
	}

	/** Si hay que tocar dos veces. Si no le llega, basta una para saberlo. */
	private boolean cara() {
		return this.boton != null && this.precio >= Compras.CARO && !this.boton.startsWith("&7");
	}

	/**
	 * La pone en su estante.
	 *
	 * @param elegida si es la que se ve al abrir
	 * @param confirmar si ya se ha tocado una vez el botón de algo caro
	 * @param preguntar lo que se hace la primera vez
	 */
	void colocar(Aspecto a, boolean elegida, boolean confirmar, Runnable preguntar) {
		boolean gris = this.boton == null || this.boton.startsWith("&7"), pregunta = this.cara() && !confirmar;
		List<Aspecto.Toque> toques = this.boton == null ? List.of() : List.of(new Aspecto.Toque(
			gris ? Aspecto.Papel.GRIS : this.cara() && confirmar ? Aspecto.Papel.VERDE : Aspecto.Papel.ORO, this.cara() && confirmar ? Compras.rotulo("Confirmar", this.precio) : this.boton, pregunta ? preguntar : this.hacer
		));
		a.articulo(this.ver, this.nombre, this.precio, this.estado, !gris, this.que, toques, elegida);
	}

	/** Los huecos que faltan para que quepa, o null si cabe. */
	static Component sitio(ServerPlayer j, int huecos) {
		int hay = (int) j.getInventory().getNonEquipmentItems().stream().filter(ItemStack::isEmpty).count();
		return hay >= huecos ? null : Botonera.linea(huecos == 1 ? "&cNo te queda ningún hueco libre en el inventario." : "&cNecesitas " + huecos + " huecos libres en el inventario y tienes " + hay + ".");
	}

	/** Lo que dice el botón de comprar: el precio o lo que le falta. */
	static String comprar(ServerPlayer j, int precio) {
		return Parcelas.cuenta(j.getUUID()).monedas < precio ? "&7" + Compras.leFaltan(j, precio) : Compras.rotulo("Comprar", precio);
	}
}
