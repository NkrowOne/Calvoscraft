package gg.calvos.craft.juego;

import static gg.calvos.craft.juego.Ventanas.texto;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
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
	private VentanaCalvomatica() {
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

	static void abrir(ServerPlayer j) {
		Parcelas.Cuenta c = Parcelas.cuenta(j.getUUID());
		String tirar = c.fichas > 0 ? "&d&lUsar tirada gratis" : c.monedas >= Calvomatica.PRECIO ? "&6&lHacer una tirada · &f" + Calvomatica.PRECIO + " monedas" : "&fTe faltan " + (Calvomatica.PRECIO - c.monedas) + " monedas";
		boolean puede = c.fichas > 0 || c.monedas >= Calvomatica.PRECIO;
		ActionButton tirada = dibujado("calvoscraft:premio_tirada", boton(tirar, puede ? null : "&7Ivy entrega monedas cada día. Ve a verla", 244, puede ? "/calvomatica tirar" : "/ciudad"));
		int quedan = Calvomatica.SEGURO - c.sinOro;
		mostrar(
			j, "&6&lLa Calvomática",
			List.of(Ventanas.cifras(new Ventanas.Cifra("Monedas", Texto.numero(c.monedas)), new Ventanas.Cifra("Tiradas gratis", String.valueOf(c.fichas))), Ventanas.barra(c.sinOro, Calvomatica.SEGURO, "&6Ultrarraro &fgarantizado en &6" + quedan + (quedan == 1 ? " tirada" : " tiradas"))),
			List.of(
				puede ? Ventanas.principal(tirada) : tirada,
				dibujado("chest", boton("&bPremios", "&7Todos los que pueden tocar", 244, "/calvomatica premios")), dibujado("book", boton("&dMi colección", "&7Tus gorros, auras y demás premios", 244, "/perfil coleccion")),
				dibujado("knowledge_book", boton("&eCómo funciona", "&7Probabilidades y premios repetidos", 244, "/calvomatica ayuda"))
			),
			boton("Cerrar", null, 100, null), 1
		);
	}

	private static ActionButton dibujado(String icono, ActionButton b) {
		return Ventanas.con(b, "icono=" + icono);
	}

	private static List<MutableComponent> fila(String... celdas) {
		return Arrays.stream(celdas).map(Texto::de).toList();
	}

	static void ayuda(ServerPlayer j) {
		Parcelas.Cuenta c = Parcelas.cuenta(j.getUUID());
		String repetidas = Premios.AURAS.stream().map(Premios.Aura::rareza).distinct().sorted().map(q -> q.color + q.repetido).collect(Collectors.joining("&f, "));
		int ultima = repetidas.lastIndexOf("&f, ");
		repetidas = ultima < 0 ? repetidas : repetidas.substring(0, ultima) + "&f o " + repetidas.substring(ultima + 4);
		mostrar(
			j, "&6&l¿Cómo funciona?",
			List.of(
				texto("&fCada tirada cuesta " + Calvomatica.PRECIO + " monedas o una tirada gratis. Las monedas se consiguen cada día con Ivy y en el mercado."),
				Ventanas.tabla("Rareza:220,Probabilidad", Arrays.stream(Premios.Rareza.values()).map(r -> fila(r.color + r.nivel, "&f" + r.peso + " %")).toList()),
				Ventanas.barra(c.sinOro, Calvomatica.SEGURO, "&6Ultrarraro &fgarantizado cada " + Calvomatica.SEGURO + " tiradas. Te quedan &6" + (Calvomatica.SEGURO - c.sinOro) + "&f."),
				texto("&fUn aura repetida se cambia por " + repetidas + " &fmonedas, según su rareza.\n&7No se admite dinero real. Agáchate para omitir la animación.")
			),
			List.of(dibujado("chest", boton("&bPremios", "&7Todos los que pueden tocar", 244, "/calvomatica premios"))), volver(), 1
		);
	}

	static void premios(ServerPlayer j) {
		List<DialogBody> cuerpo = new ArrayList<>();
		for (Premios.Rareza r : Premios.Rareza.values()) {
			List<Premios.Premio> l = Premios.de(r);
			String cada = String.format(Locale.of("es"), "%.1f", r.peso / (double) l.size());
			cuerpo.add(texto(
				r.color + "&l" + r.nivel + " &7(" + r.nombre + ") &f" + r.peso + " % &7· " + cada + " % cada uno\n&f" + l.stream().map(Premios.Premio::nombre).collect(Collectors.joining("&7, &f"))
			));
		}
		mostrar(j, "&6&lPremios", cuerpo, List.of(dibujado("book", boton("&dMi colección", "&7Los que ya tienes", 244, "/perfil coleccion"))), volver(), 1);
	}
}
