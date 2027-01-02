package gg.calvos.craft.juego;

import eu.pb4.polymer.core.api.item.PolymerItemUtils;
import gg.calvos.craft.CalvosCraft;
import gg.calvos.craft.Marca;
import gg.calvos.craft.Modpack;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.Identifier;
import net.minecraft.server.dialog.ActionButton;
import net.minecraft.server.dialog.CommonButtonData;
import net.minecraft.server.dialog.action.CustomAll;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemStackTemplate;

/**
 * Un menú con objetos ({@link Botonera}) para quien lleva el modpack: una ventana suya, con todo su sitio, en lugar de un cofre (cliente/MenuPropio.java).
 * Se le manda lo que se ve. Lo que hace cada cosa se queda aquí: con un clic solo llega cuál es y qué botón de los suyos.
 */
final class VentanaDeMenu {
	static final Identifier TOCAR = Identifier.fromNamespaceAndPath(CalvosCraft.ID, "tocar");
	/** Lo que llega con un clic: qué, cuál de sus botones y, si allí se elige algo, lo elegido. Y el botón de salir. */
	static final String MIRA = "mira";
	private static final String COSA = "cosa", CUAL = "cual", SALIR = "salir";

	private final ServerPlayer j;
	private final MutableComponent titulo;
	private final List<ActionButton> cosas = new ArrayList<>();
	private final Map<String, List<Runnable>> hace = new HashMap<>();

	/** @param cual cómo se dibuja: los nombres están en cliente/MenuPropio.java. @param figura la de la cabecera, que da también el color */
	VentanaDeMenu(ServerPlayer j, String cual, String figura, String titulo) {
		this.j = j;
		this.titulo = Component.literal(titulo);
		this.dato("v", 1).dato("menu", cual).dato("figura", figura);
	}

	static boolean usa(ServerPlayer j) {
		return Modpack.de(j) == Modpack.Estado.AL_DIA;
	}

	/** Un dato de una ventana o de una de sus cosas: «clave=valor». Los puntos y coma los separan. */
	static String marca(String clave, Object valor) {
		return clave + "=" + String.valueOf(valor).replace(';', ',');
	}

	VentanaDeMenu dato(String clave, Object valor) {
		Marca.poner(this.titulo, marca(clave, valor));
		return this;
	}

	/** Un botón que no es de ninguna cosa. Qué dice y dónde va es asunto de la ventana. */
	VentanaDeMenu hace(String clave, Runnable... que) {
		this.hace.put(clave, Arrays.asList(que));
		return this;
	}

	/** @param que su explicación, o null. @param objeto el suyo, o vacío. @param marcas cómo es, separadas por puntos y coma. @param botones lo que se puede hacer con ella */
	VentanaDeMenu cosa(String clave, String nombre, String que, ItemStack objeto, String marcas, List<Runnable> botones) {
		MutableComponent c = Marca.poner(Texto.de(nombre), marca("pieza", clave) + (marcas.isEmpty() ? "" : ";" + marcas));
		if (!objeto.isEmpty()) {
			// Los de los mods que solo lleva el servidor, como los ve él.
			ItemStack visto = PolymerItemUtils.getPolymerItemStack(objeto, this.j.connection.getPacketContext(), this.j.registryAccess());
			c.withStyle(s -> s.withHoverEvent(new HoverEvent.ShowItem(ItemStackTemplate.fromNonEmptyStack(visto))));
		}
		this.cosas.add(new ActionButton(new CommonButtonData(c, Optional.ofNullable(que).filter(t -> !t.isEmpty()).map(Texto::de), 100), Optional.empty()));
		return this.hace(clave, botones.toArray(Runnable[]::new));
	}

	/** @param salir lo del botón de volver, o null si solo se cierra */
	void enviar(Camino.Paso paso, Runnable salir) {
		if (salir != null) {
			this.hace(SALIR, salir);
		}
		// El que pulsa por todos: lleva el número de la ventana.
		this.cosas.add(new ActionButton(new CommonButtonData(Marca.poner(Component.literal("Elegir"), "tocar"), 100), Optional.of(new CustomAll(TOCAR, Optional.empty()))));
		Ventanas.deMenu(this.j, paso, this.titulo, this.cosas, salir == null ? Ventanas.boton("Cerrar", null, 100, null) : Ventanas.con(Ventanas.boton("Volver", null, 100, new CustomAll(TOCAR, Optional.of(deSalir()))), "volver"));
	}

	private static CompoundTag deSalir() {
		CompoundTag t = new CompoundTag();
		t.putString(COSA, SALIR);
		return t;
	}

	/** Lo que hace ese clic, o null si aquí ya no hay nada así. */
	Runnable de(CompoundTag clic) {
		List<Runnable> l = this.hace.getOrDefault(clic.getStringOr(COSA, ""), List.of());
		int n = clic.getIntOr(CUAL, 0);
		return n >= 0 && n < l.size() ? l.get(n) : null;
	}
}
