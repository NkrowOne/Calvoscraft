package gg.calvos.craft.juego;

import com.google.gson.JsonPrimitive;
import com.mojang.serialization.JsonOps;
import gg.calvos.craft.CalvosCraft;
import gg.calvos.craft.ciudad.CalvosEnlaces;
import gg.calvos.craft.ciudad.Plano;
import java.net.URI;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import net.minecraft.core.Holder;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.dialog.ActionButton;
import net.minecraft.server.dialog.CommonButtonData;
import net.minecraft.server.dialog.CommonDialogData;
import net.minecraft.server.dialog.Dialog;
import net.minecraft.server.dialog.DialogAction;
import net.minecraft.server.dialog.Input;
import net.minecraft.server.dialog.MultiActionDialog;
import net.minecraft.server.dialog.action.Action;
import net.minecraft.server.dialog.action.CommandTemplate;
import net.minecraft.server.dialog.action.CustomAll;
import net.minecraft.server.dialog.action.ParsedTemplate;
import net.minecraft.server.dialog.action.StaticAction;
import net.minecraft.server.dialog.body.DialogBody;
import net.minecraft.server.dialog.body.PlainMessage;
import net.minecraft.server.dialog.input.TextInput;
import net.minecraft.server.level.ServerPlayer;

/** Ventanas con botones del propio Minecraft: funcionan sin instalar nada. */
public final class Ventanas {
	static final Identifier ENTRAR = Identifier.fromNamespaceAndPath(CalvosCraft.ID, "entrar");
	static final Identifier SALIR = Identifier.fromNamespaceAndPath(CalvosCraft.ID, "salir");
	static final Identifier AMIGO = Identifier.fromNamespaceAndPath(CalvosCraft.ID, "amigo");

	private Ventanas() {
	}

	private static DialogBody texto(String t) {
		return new PlainMessage(Texto.de(t), 320);
	}

	private static List<DialogBody> cuerpo(String t) {
		// El logo es un glifo alto: las líneas vacías le reservan el sitio.
		List<DialogBody> l = new ArrayList<>();
		l.add(new PlainMessage(Component.literal("\n\n").append(Texto.logo()).append("\n"), 320));
		l.add(texto(t));
		return l;
	}

	private static Input campo(String clave, String nombre) {
		return new Input(clave, new TextInput(220, Texto.de(nombre), true, "", 64, Optional.empty()));
	}

	private static ActionButton boton(String nombre, String ayuda, int ancho, Action accion) {
		return new ActionButton(new CommonButtonData(Texto.de(nombre), Optional.ofNullable(ayuda).map(Texto::de), ancho), Optional.ofNullable(accion));
	}

	private static Action orden(String comando) {
		return new StaticAction(new ClickEvent.RunCommand(comando));
	}

	private static Action enlace(String url) {
		return new StaticAction(new ClickEvent.OpenUrl(URI.create(url)));
	}

	private static Action propia(Identifier id) {
		return new CustomAll(id, Optional.empty());
	}

	private static Action plantilla(String texto) {
		return new CommandTemplate(ParsedTemplate.CODEC.parse(JsonOps.INSTANCE, new JsonPrimitive(texto)).getOrThrow());
	}

	private static void abrir(
		ServerPlayer j, String titulo, boolean cerrable, DialogAction despues, List<DialogBody> cuerpo, List<Input> campos, List<ActionButton> botones, ActionButton salida, int columnas
	) {
		Dialog d = new MultiActionDialog(
			new CommonDialogData(Texto.de(titulo), Optional.empty(), cerrable, false, despues, cuerpo, campos), botones, Optional.ofNullable(salida), columnas
		);
		j.openDialog(Holder.direct(d));
	}

	static void entrar(ServerPlayer j, boolean registrado, String error) {
		String saludo = registrado ? "&fHola otra vez, &b" + j.getGameProfile().name() : "&f¡Hola, &b" + j.getGameProfile().name() + "&f! Elige una contraseña.";
		abrir(
			j, registrado ? "&lIniciar sesión" : "&lCrear cuenta", false, DialogAction.WAIT_FOR_RESPONSE, cuerpo(error == null ? saludo : "&c" + error),
			registrado ? List.of(campo("clave", "Contraseña")) : List.of(campo("clave", "Contraseña"), campo("otra", "Repítela")),
			List.of(boton(registrado ? "&f&lEntrar" : "&f&lCrear cuenta y entrar", null, 200, propia(ENTRAR))), boton("Salir", null, 100, propia(SALIR)), 1
		);
	}

	static void bienvenida(ServerPlayer j) {
		abrir(
			j, "&l¡Bienvenido a la ciudad!", true, DialogAction.CLOSE, cuerpo("&fTienes un terreno &agratis y protegido&f. Fuera de la ciudad, &cvale todo&f."), List.of(),
			List.of(
				boton("&a&lDame mi parcela", "&7Te llevo a tu terreno", 200, orden("/parcela")),
				boton("&b&lDar una vuelta", "&7Pasea y habla con Ivy", 200, null),
				boton("&6&lIr a la aventura", "&7Un sitio al azar del mundo. Hay PvP", 200, orden("/salvaje"))
			),
			null, 1
		);
	}

	static void ayuda(ServerPlayer j) {
		abrir(
			j, "&l¿Qué quieres hacer?", true, DialogAction.CLOSE, List.of(), List.of(),
			List.of(
				boton("&aMis parcelas", "&7Ir, conseguir otra más grande…", 150, orden("/parcela lista")),
				boton("&aAñadir a un amigo", "&7Para construir juntos en tus parcelas", 150, propia(AMIGO)),
				boton("&dIvy", "&7Regalo diario, monedas, cura…", 150, orden("/menu")),
				boton("&6Calvomática", "&7Tira y llévate gorros, auras y más", 150, orden("/calvomatica")),
				boton("&bPlaza", "&7/ciudad", 150, orden("/ciudad")),
				boton("&6Mundo salvaje", "&7/salvaje · un sitio al azar, con PvP", 150, orden("/salvaje")),
				boton("&eGuardar esta casa", "&7/sethome", 150, orden("/sethome casa")),
				boton("&eVolver a casa", "&7/home", 150, orden("/home casa")),
				boton("&6Cazacalvas", "&7Quién ha ganado más peleas", 150, orden("/calvas")),
				boton("&9Discord", "&7discord.gg/Calvos", 150, enlace(CalvosEnlaces.DISCORD)),
				boton("&3calvos.gg", "&7Nuestra web", 150, enlace(CalvosEnlaces.WEB))
			),
			boton("Cerrar", null, 100, null), 2
		);
	}

	static void amigo(ServerPlayer j) {
		abrir(
			j, "&lConstruir con un amigo", true, DialogAction.CLOSE, List.of(texto("&fPodrá construir y abrir cofres en tus parcelas.")), List.of(campo("nombre", "Nombre del amigo")),
			List.of(boton("&aAñadir", null, 120, plantilla("parcela amigo añadir $(nombre)")), boton("&cQuitar", null, 120, plantilla("parcela amigo quitar $(nombre)"))),
			boton("Cerrar", null, 100, null), 2
		);
	}

	private static String saldo(ServerPlayer j) {
		Parcelas.Cuenta c = Parcelas.cuenta(j.getUUID());
		return "&fTienes &e&l" + c.monedas + " monedas" + (c.fichas > 0 ? " &fy &d&l" + c.fichas + (c.fichas == 1 ? " tirada gratis" : " tiradas gratis") : "");
	}

	static void parcelas(ServerPlayer j) {
		List<Plano.Parcela> mias = Parcelas.de(j.getUUID());
		Plano.Tamano falta = Parcelas.siguiente(j.getUUID());
		List<ActionButton> botones = new ArrayList<>();
		for (Plano.Parcela p : mias) {
			botones.add(boton("&aIr a la " + p.tamano().nombre + " &7(" + p.lado() + "×" + p.lado() + ")", "&7Parcela " + p.id(), 250, orden("/parcela ir " + p.id())));
		}
		for (Plano.Tamano t : Plano.Tamano.values()) {
			if (falta != null && t.ordinal() >= falta.ordinal() && mias.stream().noneMatch(p -> p.tamano() == t)) {
				String medida = Plano.PARCELAS.stream().filter(p -> p.tamano() == t).findFirst().map(p -> p.lado() + "×" + p.lado()).orElse("");
				String precio = t.precio == 0 ? "gratis" : t.precio + " monedas";
				botones.add(
					t == falta
						? boton("&f&lConseguir la " + t.nombre + " &e" + precio, "&7De " + medida + ". Quedan " + Parcelas.libres(t) + ", te doy la más céntrica", 250, orden("/parcela conseguir"))
						: boton("&8La " + t.nombre + " (" + medida + ") " + precio, "&7Antes necesitas la " + falta.nombre, 250, null)
				);
			}
		}
		if (falta != null && j.level().dimension() == net.minecraft.world.level.Level.OVERWORLD) {
			Plano.Parcela aqui = Plano.parcelaEn(j.getBlockX(), j.getBlockZ());
			if (aqui != null && aqui.tamano() == falta && Parcelas.libre(aqui)) {
				botones.add(boton("&b&lQuiero esta de aquí &7(la " + aqui.id() + ")", null, 250, orden("/parcela elegir")));
			}
		}
		abrir(
			j, "&lMis parcelas", true, DialogAction.CLOSE, List.of(texto(saldo(j) + "\n&7Puedes tener tres. ¿Quieres una en concreto? Ponte encima y abre esto.")), List.of(), botones, boton("Cerrar", null, 100, null), 1
		);
	}

	static void calvomatica(ServerPlayer j) {
		Parcelas.Cuenta c = Parcelas.cuenta(j.getUUID());
		String tabla = String.join("   ", Calvomatica.tabla().values());
		abrir(
			j, "&6&lLa Calvomática", true, DialogAction.CLOSE,
			List.of(texto(saldo(j)), texto(tabla + "\n&7Dorado seguro como mucho en &6" + (Calvomatica.SEGURO - c.sinOro) + " &7tiradas")), List.of(),
			List.of(
				boton(c.fichas > 0 ? "&d&l¡Tirar gratis!" : "&6&l¡Tirar! &e" + Calvomatica.PRECIO + " monedas", null, 220, orden("/calvomatica tirar")),
				boton("&bQué puede tocar", null, 220, orden("/calvomatica premios")),
				boton("&dMis auras", "&7Partículas que te acompañan", 220, orden("/calvomatica auras"))
			),
			boton("Cerrar", null, 100, null), 1
		);
	}

	static void premios(ServerPlayer j) {
		List<DialogBody> cuerpo = new ArrayList<>();
		for (Premios.Rareza r : Premios.Rareza.values()) {
			String lista = String.join("&7, &f", Premios.de(r).stream().map(Premios.Premio::nombre).toList());
			cuerpo.add(texto(r.color + "&l" + r.nombre + " &7(" + r.peso + " %)\n&f" + lista));
		}
		abrir(j, "&6&lQué puede tocar", true, DialogAction.CLOSE, cuerpo, List.of(), List.of(boton("&6Volver a la máquina", null, 180, orden("/calvomatica"))), null, 1);
	}

	static void auras(ServerPlayer j) {
		Parcelas.Cuenta c = Parcelas.cuenta(j.getUUID());
		List<ActionButton> botones = new ArrayList<>();
		for (Premios.Aura a : Premios.AURAS) {
			boolean tiene = c.auras.contains(a.clave());
			botones.add(
				boton((tiene ? a.rareza().color : "&8") + a.nombre() + (a.clave().equals(c.aura) ? " &a✔" : ""), tiene ? null : "&7Sale en la Calvomática", 220, tiene ? orden("/calvomatica aura " + a.clave()) : null)
			);
		}
		botones.add(boton("&7Ninguna", null, 220, orden("/calvomatica aura ninguna")));
		abrir(j, "&d&lMis auras", true, DialogAction.CLOSE, List.of(), List.of(), botones, boton("Cerrar", null, 100, null), 1);
	}
}
