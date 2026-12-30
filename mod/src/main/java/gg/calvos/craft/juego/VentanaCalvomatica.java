package gg.calvos.craft.juego;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.stream.Collectors;
import net.minecraft.core.Holder;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.dialog.ActionButton;
import net.minecraft.server.dialog.CommonButtonData;
import net.minecraft.server.dialog.CommonDialogData;
import net.minecraft.server.dialog.DialogAction;
import net.minecraft.server.dialog.MultiActionDialog;
import net.minecraft.server.dialog.NoticeDialog;
import net.minecraft.server.dialog.action.StaticAction;
import net.minecraft.server.dialog.body.DialogBody;
import net.minecraft.server.dialog.body.PlainMessage;
import net.minecraft.server.level.ServerPlayer;

/** Las ventanas de la Calvomática: la principal, la ayuda del «?», los premios y las auras. */
final class VentanaCalvomatica {
	private static final int ANCHO = 300;

	private VentanaCalvomatica() {
	}

	private static DialogBody cuerpo(Component c) {
		return new PlainMessage(c, ANCHO);
	}

	private static DialogBody lineas(Component una, Component otra) {
		return cuerpo(Component.empty().append(una).append("\n").append(otra));
	}

	private static MutableComponent con(String icono, String texto) {
		return Component.empty().append(Ruleta.icono(icono)).append(Texto.de(" " + texto));
	}

	private static ActionButton boton(String nombre, String ayuda, int ancho, String comando) {
		return new ActionButton(
			new CommonButtonData(Texto.de(nombre), Optional.ofNullable(ayuda).map(Texto::de), ancho), Optional.ofNullable(comando).map(c -> new StaticAction(new ClickEvent.RunCommand(c)))
		);
	}

	private static void mostrar(ServerPlayer j, String titulo, List<DialogBody> cuerpo, List<ActionButton> botones, ActionButton salida, int columnas) {
		if (Formularios.usa(j)) {
			Formularios.ventana(j, Texto.de(titulo), true, cuerpo, List.of(), botones, salida);
			return;
		}
		CommonDialogData datos = new CommonDialogData(Texto.de(titulo), Optional.empty(), true, false, DialogAction.CLOSE, cuerpo, List.of());
		j.openDialog(Holder.direct(botones.isEmpty() ? new NoticeDialog(datos, salida) : new MultiActionDialog(datos, botones, Optional.of(salida), columnas)));
	}

	private static ActionButton volver() {
		return boton("Volver", null, 120, "/calvomatica");
	}

	static void abrir(ServerPlayer j) {
		Parcelas.Cuenta c = Parcelas.cuenta(j.getUUID());
		MutableComponent saldo = con("item/gold_ingot", "&e&l" + c.monedas + " &fmonedas");
		if (c.fichas > 0) {
			saldo.append(Texto.de("    ")).append(con("item/name_tag", "&d&l" + c.fichas + (c.fichas == 1 ? " &ftirada gratis" : " &ftiradas gratis")));
		}
		// Una barra que se llena hacia el dorado seguro.
		String barra = "&6&l" + "|".repeat(c.sinOro) + "&8&l" + "|".repeat(Calvomatica.SEGURO - c.sinOro);
		String tirar = c.fichas > 0 ? "&d&lUsar tirada gratis" : c.monedas >= Calvomatica.PRECIO ? "&6&lHacer una tirada · &f" + Calvomatica.PRECIO + " monedas" : "&7Te faltan " + (Calvomatica.PRECIO - c.monedas) + " monedas · &dVer a Ivy";
		boolean puede = c.fichas > 0 || c.monedas >= Calvomatica.PRECIO;
		mostrar(
			j, "&6&lLa Calvomática", List.of(cuerpo(saldo), cuerpo(Texto.de(barra + "\n&6Ultrarraro &fgarantizado en &6" + (Calvomatica.SEGURO - c.sinOro)))),
			List.of(
				boton("&bPremios", "&7Lista completa de premios", 80, "/calvomatica premios"), boton("&dMis auras", "&7Partículas que te acompañan", 80, "/calvomatica auras"),
				boton("&e&l? &fAyuda", "&7Cómo funciona", 80, "/calvomatica ayuda"), boton(tirar, puede ? null : "&7Ivy entrega monedas cada día", 244, puede ? "/calvomatica tirar" : "/ciudad")
			),
			boton("Cerrar", null, 100, null), 3
		);
	}

	private static String porcentaje(Premios.Rareza r) {
		return r.color + "■ " + r.nivel + " &f" + r.peso + " %";
	}

	static void ayuda(ServerPlayer j) {
		Parcelas.Cuenta c = Parcelas.cuenta(j.getUUID());
		Premios.Rareza[] r = Premios.Rareza.values();
		String repetidas = Premios.AURAS.stream().map(Premios.Aura::rareza).distinct().sorted().map(q -> q.color + q.repetido).collect(Collectors.joining("&f, "));
		int ultima = repetidas.lastIndexOf("&f, ");
		repetidas = ultima < 0 ? repetidas : repetidas.substring(0, ultima) + "&f o " + repetidas.substring(ultima + 4);
		mostrar(
			j, "&6&l¿Cómo funciona?",
			List.of(
				lineas(con("item/gold_ingot", "&eMonedas: &fcada día con Ivy y en el mercado"), con("item/name_tag", "&eUna tirada: &f" + Calvomatica.PRECIO + " monedas o una tirada gratis")),
				cuerpo(Texto.de(porcentaje(r[0]) + "    " + porcentaje(r[1]) + "\n" + porcentaje(r[2]) + "    " + porcentaje(r[3]))),
				lineas(con("item/nether_star", "&6Ultrarraro &fgarantizado cada " + Calvomatica.SEGURO + " tiradas. Te quedan &6" + (Calvomatica.SEGURO - c.sinOro)), con("item/ender_pearl", "&eAura repetida: &fse cambia por " + repetidas + " &fmonedas, según su rareza")),
				cuerpo(Texto.de("&7El premio se decide al pulsar. No se admite dinero real.\n&7Agáchate para omitir la animación."))
			),
			List.of(boton("&bPremios", "&7Lista completa de premios", 120, "/calvomatica premios")), volver(), 1
		);
	}

	static void premios(ServerPlayer j) {
		List<DialogBody> cuerpo = new ArrayList<>();
		for (Premios.Rareza r : Premios.Rareza.values()) {
			List<Premios.Premio> l = Premios.de(r);
			String cada = String.format(java.util.Locale.of("es"), "%.1f", r.peso / (double) l.size());
			cuerpo.add(cuerpo(Texto.de(
				r.color + "&l" + r.nivel + " &7(" + r.nombre + ") &f" + r.peso + " % &7· " + cada + " % cada uno\n" + l.stream().map(p -> r.color + p.nombre()).collect(Collectors.joining("&8, "))
			)));
		}
		mostrar(j, "&6&lPremios", cuerpo, List.of(), volver(), 1); // Solo «Volver», que no se desplaza con la lista.
	}

	static void auras(ServerPlayer j) {
		Parcelas.Cuenta c = Parcelas.cuenta(j.getUUID());
		List<ActionButton> botones = new ArrayList<>();
		for (Premios.Aura a : Premios.AURAS) {
			boolean tiene = c.auras.contains(a.clave());
			botones.add(boton(
				(tiene ? a.rareza().color : "&7") + a.nombre() + (a.clave().equals(c.aura) ? " &a✔" : ""), tiene ? null : "&7Premio de la Calvomática", 220, tiene ? "/calvomatica aura " + a.clave() : null
			));
		}
		botones.add(boton("&7Ninguna", null, 220, "/calvomatica aura ninguna"));
		mostrar(j, "&d&lMis auras", List.of(), botones, volver(), 1);
	}
}
