package gg.calvos.craft.juego;

import static gg.calvos.craft.juego.Ventanas.texto;

import gg.calvos.craft.juego.Premios.Capsula;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import java.util.stream.Collectors;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.dialog.ActionButton;
import net.minecraft.server.dialog.CommonButtonData;
import net.minecraft.server.dialog.DialogAction;
import net.minecraft.server.dialog.action.StaticAction;
import net.minecraft.server.dialog.body.DialogBody;
import net.minecraft.server.level.ServerPlayer;

/** Las ventanas de la Calvomática: la principal, cómo funciona y los premios. */
final class VentanaCalvomatica {
	private static final String[] ICONOS = {"calvoscraft:calvomatica/capsula_rojo", "calvoscraft:arma/trompeta", "calvoscraft:arma/medianoche"};

	private VentanaCalvomatica() {
	}

	/** Cómo se ve una cápsula en Bedrock. */
	static String dibujo(Capsula c) {
		return Formularios.imagen(ICONOS[c.ordinal()]);
	}

	private static ActionButton boton(String nombre, String ayuda, int ancho, String comando) {
		return new ActionButton(
			new CommonButtonData(Texto.de(nombre), Optional.ofNullable(ayuda).map(Texto::de), ancho), Optional.ofNullable(comando).map(c -> new StaticAction(new ClickEvent.RunCommand(c)))
		);
	}

	private static void mostrar(ServerPlayer j, String titulo, List<DialogBody> cuerpo, List<ActionButton> botones, ActionButton salida, int columnas) {
		Ventanas.abrir(j, titulo, true, DialogAction.CLOSE, cuerpo, List.of(), botones, salida, columnas);
	}

	private static ActionButton volver() {
		return boton("Volver", null, 120, "/calvomatica");
	}

	private static ActionButton dibujado(String icono, ActionButton b) {
		return Ventanas.con(b, "icono=" + icono);
	}

	private static List<MutableComponent> fila(String... celdas) {
		return Arrays.stream(celdas).map(Texto::de).toList();
	}

	static void ayuda(ServerPlayer j) {
		Parcelas.Cuenta c = Parcelas.cuenta(j.getUUID());
		boolean lista = Formularios.usa(j); // En Bedrock, las tablas no llevan los nombres de las columnas.
		mostrar(
			j, "&6&l¿Cómo funciona?",
			List.of(
				texto("&fHay tres cápsulas. Las tiradas gratis de la Calvomática son para la clásica. Las monedas se consiguen cada día con Ivy y en el Mercado."),
				Ventanas.tabla("Cápsula:120,Precio:90,Qué contiene", Arrays.stream(Capsula.values()).map(x -> fila("&f" + x.nombre, (lista ? "&e¤" : "&e") + x.precio, "&7" + x.que)).toList()),
				Ventanas.tabla(
					"Rareza:90,Probabilidad:90,Repetido:70,Elegir uno",
					Arrays.stream(Premios.Rareza.values()).map(r -> lista ? enLista(r) : fila(r.color + r.nivel, "&f" + r.peso + " %", r.vales == 0 ? "&7—" : "&f" + r.vales + (r.vales == 1 ? " vale" : " vales"), r.vales == 0 ? "&7—" : "&f" + r.canje() + " vales")).toList()
				),
				Ventanas.barra(c.sinOro, Calvomatica.SEGURO, "&6Ultrarraro &fgarantizado cada " + Calvomatica.SEGURO + " tiradas de una misma cápsula. En la clásica te quedan &6" + (Calvomatica.SEGURO - c.sinOro) + "&f."),
				texto("&fLos premios permanentes repetidos se convierten en vales. Con ellos eliges el gorro o el aura que te falte en «Mi colección», el arma en la Armería, con Fausto; el instrumento en Musicalvos, el objeto en el Bazar y el complemento en la Sastrería. Un arma cuesta el doble. Tienes &e" + c.vales + (c.vales == 1 ? " vale" : " vales") + "&f.\n&7No se admite dinero real. Agáchate para omitir la animación.")
			),
			List.of(dibujado("chest", boton("&bPremios", "&7Todos los que pueden tocar", 244, "/calvomatica premios"))), volver(), 1
		);
	}

	private static List<MutableComponent> enLista(Premios.Rareza r) {
		return r.vales == 0 ? fila(r.color + r.nivel, "&f" + r.peso + " %")
			: fila(r.color + r.nivel, "&f" + r.peso + " %", "&7Repetido, &f" + r.vales + (r.vales == 1 ? " vale" : " vales"), "&7Elegir uno, &f" + r.canje() + " vales");
	}

	static void premios(ServerPlayer j, Capsula capsula) {
		List<DialogBody> cuerpo = new ArrayList<>();
		for (Premios.Rareza r : Premios.Rareza.values()) {
			List<Premios.Premio> l = Premios.de(capsula, r);
			if (l.isEmpty()) {
				continue;
			}
			cuerpo.add(texto(
				r.color + "&l" + r.nivel + " &7(" + r.nombre + ") &f" + r.peso + " % &7· " + Premios.cada(capsula, r) + " cada uno\n&f" + l.stream().map(Premios.Premio::nombre).collect(Collectors.joining("&7, &f"))
			));
		}
		List<ActionButton> botones = new ArrayList<>(Arrays.stream(Capsula.values()).filter(x -> x != capsula).map(x -> dibujado(ICONOS[x.ordinal()], boton("&f" + x.nombre, "&7" + x.que, 160, "/calvomatica premios" + (x == Capsula.CLASICA ? "" : " " + x.clave())))).toList());
		botones.add(capsula == Capsula.CLASICA ? dibujado("book", boton("&dMi colección", "&7Los que ya tienes", 160, "/perfil coleccion")) : dibujado("anvil", boton("&dLos que tengo", capsula == Capsula.ARMAS ? "&7Tus armas especiales" : "&7Tus objetos e instrumentos", 160, capsula == Capsula.ARMAS ? "/taller armas" : "/taller feria")));
		mostrar(j, "&6&lPremios", cuerpo, botones, volver(), 3);
	}
}
