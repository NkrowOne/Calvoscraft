package gg.calvos.craft.juego;

import com.google.gson.JsonPrimitive;
import com.mojang.serialization.JsonOps;
import gg.calvos.craft.CalvosCraft;
import gg.calvos.craft.Modpack;
import gg.calvos.craft.ciudad.CalvosEnlaces;
import gg.calvos.craft.ciudad.Plano;
import java.net.URI;
import java.util.ArrayList;
import java.util.Comparator;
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
			j, registrado ? "&lIniciar sesión" : "&lCrear cuenta", false, DialogAction.WAIT_FOR_RESPONSE,
			cuerpo(error == null ? saludo : "&c" + error),
			registrado ? List.of(campo("clave", "Contraseña")) : List.of(campo("clave", "Contraseña"), campo("otra", "Repítela")),
			List.of(boton(registrado ? "&f&lEntrar" : "&f&lCrear cuenta y entrar", null, 200, propia(ENTRAR))), boton("Salir", null, 100, propia(SALIR)), 1
		);
	}

	static void bienvenida(ServerPlayer j) {
		abrir(
			j, "&l¡Bienvenido a la ciudad!", true, DialogAction.CLOSE,
			cuerpo("&fTu parcela es &agratis y protegida&f. Fuera del muro, &chay PvP&f."), List.of(),
			List.of(
				boton("&a&lReclamar mi parcela", "&7Te llevo a tu terreno gratis", 210, orden("/parcela")),
				boton("&b&lDar una vuelta", "&7La plaza, Ivy y la noria", 210, null),
				boton("&6&lIr a la aventura", "&7Un sitio al azar del mundo · Hay PvP", 210, orden("/salvaje"))
			),
			null, 1
		);
	}

	static void ayuda(ServerPlayer j) {
		abrir(
			j, "&l¿Qué quieres hacer?", true, DialogAction.CLOSE,
			List.of(texto(saldo(j) + "\n&7Regalo diario, encargos y cura: &dIvy&7, en la plaza.")), List.of(),
			List.of(
				boton("&aMis parcelas", "&7Ir a tu terreno o conseguir otro", 150, orden("/parcela lista")),
				boton("&aAmigos", "&7Quién puede construir contigo", 150, propia(AMIGO)),
				boton("&bIr a la plaza", "&7/ciudad", 150, orden("/ciudad")),
				boton("&6Mundo salvaje", "&7/salvaje · Explorar, con PvP", 150, orden("/salvaje")),
				boton("&eGuardar casa", "&7/sethome · Marca este sitio", 150, orden("/sethome casa")),
				boton("&eVolver a casa", "&7/home · Va al sitio marcado", 150, orden("/home casa")),
				boton("&fDiscord", "&7discord.gg/Calvos", 150, enlace(CalvosEnlaces.DISCORD)),
				switch (Modpack.de(j)) {
					case VIEJO -> boton("&aActualizar modpack", "&7Hay una versión nueva", 150, enlace(CalvosEnlaces.MODPACK));
					case NO -> boton("&aInstalar modpack", "&7Voz, mapa y gestos. Es opcional", 150, enlace(CalvosEnlaces.MODPACK));
					default -> boton("&fWeb", "&7calvos.gg", 150, enlace(CalvosEnlaces.WEB));
				}
			),
			boton("Cerrar", null, 100, null), 2
		);
	}

	static void amigo(ServerPlayer j) {
		List<ActionButton> botones = new ArrayList<>();
		botones.add(boton("&aAñadir", null, 220, plantilla("parcela amigo añadir $(nombre)")));
		List<String> tiene = Parcelas.amigos(j.getUUID());
		for (String a : tiene) {
			botones.add(boton("&f" + a + "  &c✕", "&7Quitar: ya no podrá construir contigo", 220, orden("/parcela amigo quitar " + a)));
		}
		abrir(
			j, "&lAmigos", true, DialogAction.CLOSE,
			List.of(texto("&fConstruyen y abren cofres en todas tus parcelas, también cuando no estás." + (tiene.isEmpty() ? "" : "\n&7Tus amigos, para quitarlos:"))),
			List.of(campo("nombre", "Nombre del amigo")), botones, boton("Cerrar", null, 100, null), 1
		);
	}

	private static String saldo(ServerPlayer j) {
		Parcelas.Cuenta c = Parcelas.cuenta(j.getUUID());
		return "&fTienes &e&l" + c.monedas + " monedas" + (c.fichas > 0 ? " &fy &d&l" + c.fichas + (c.fichas == 1 ? " tirada gratis" : " tiradas gratis") : "");
	}

	private static String medida(Plano.Tamano t) {
		return Plano.PARCELAS.stream().filter(p -> p.tamano() == t).findFirst().map(p -> p.lado() + "×" + p.lado()).orElse("");
	}

	/** Las que tiene, y la siguiente que puede conseguir. */
	static void parcelas(ServerPlayer j) {
		Plano.Tamano falta = Parcelas.siguiente(j.getUUID());
		List<ActionButton> botones = new ArrayList<>();
		for (Plano.Parcela p : Parcelas.de(j.getUUID())) {
			botones.add(boton("&aIr a la " + p.tamano().nombre + " &7· " + p.lado() + "×" + p.lado(), "&7Parcela " + p.id(), 230, orden("/parcela ir " + p.id())));
		}
		String nota = "&fYa tienes las tres. ¡A construir!";
		if (falta != null) {
			int resta = falta.precio - Parcelas.cuenta(j.getUUID()).monedas;
			String precio = falta.precio == 0 ? "gratis" : falta.precio + " monedas";
			nota = resta > 0
				? "&fSiguiente: &e" + falta.nombre + " de " + medida(falta) + "&f, " + precio + ". Te faltan &e" + resta + "&f."
				: "&fPuedes quedarte una &a" + falta.nombre + "&f de " + medida(falta) + ": " + precio + ".";
			if (resta <= 0) {
				botones.add(boton("&e&lElegir mi parcela " + falta.nombre, "&7Quedan " + Parcelas.libres(falta) + " libres", 230, orden("/parcela libres")));
			}
		}
		if (!Parcelas.de(j.getUUID()).isEmpty()) {
			botones.add(boton("&bAmigos", "&7Quién puede construir contigo", 230, propia(AMIGO)));
		}
		abrir(j, "&lMis parcelas", true, DialogAction.CLOSE, List.of(texto(saldo(j) + "\n" + nota)), List.of(), botones, boton("Cerrar", null, 100, null), 1);
	}

	/** Unas cuantas del tamaño que toca, de la más céntrica a la más apartada, para ir a verlas antes de decidir. */
	static void libres(ServerPlayer j) {
		Plano.Tamano t = Parcelas.siguiente(j.getUUID());
		if (t == null) {
			parcelas(j);
			return;
		}
		List<ActionButton> botones = new ArrayList<>();
		Plano.PARCELAS.stream().filter(p -> p.tamano() == t && Parcelas.libre(p)).sorted(Comparator.comparingDouble(p -> p.cartel().distSqr(Plano.SPAWN))).limit(12).forEach(p -> {
			int pasos = (int) Math.sqrt(p.cartel().distSqr(Plano.SPAWN));
			botones.add(boton("&fNº " + p.id() + " &7· a " + pasos + " m", "&7Ir a verla", 110, orden("/parcela ver " + p.id())));
		});
		abrir(
			j, "&lElegir parcela " + t.nombre, true, DialogAction.CLOSE,
			List.of(texto(botones.isEmpty() ? "&cNo queda ninguna libre de este tamaño." : "&fVe a verlas. Para quedarte una, haz clic en su cartel.")),
			List.of(), botones.isEmpty() ? List.of(boton("Volver", null, 110, orden("/parcela lista"))) : botones, boton("Cerrar", null, 100, null), 3
		);
	}

	/** Lo que sale al hacer clic en el cartel de una parcela. */
	static void cartel(ServerPlayer j, Plano.Parcela p) {
		Parcelas.Titulo t = Parcelas.titulo(p.id());
		String que = "&fParcela &e" + p.tamano().nombre + "&f de " + p.lado() + "×" + p.lado() + ", con sótano.";
		List<ActionButton> botones = new ArrayList<>();
		if (t == null) {
			String pega = Parcelas.pega(j.getUUID(), p);
			if (pega == null) {
				botones.add(boton("&a&lMe la quedo" + (p.tamano().precio == 0 ? "" : " &e" + p.tamano().precio + " monedas"), null, 220, orden("/parcela quedarme " + p.id())));
			}
			que += "\n" + (pega != null ? pega : p.tamano().precio == 0 ? "&aEs gratis." : saldo(j));
		} else if (t.dueno.equals(j.getUUID())) {
			botones.add(boton("&bAmigos", "&7Quién puede construir contigo", 220, propia(AMIGO)));
			botones.add(boton("&cDejar esta parcela", "&7Se borra todo lo que hay", 220, orden("/parcela dejar " + p.id())));
		} else {
			que += "\n&fEs de &6" + Parcelas.nombre(t.dueno) + (Parcelas.puede(p.id(), j.getUUID()) ? "&f. Puedes construir aquí." : "&f.");
		}
		if (botones.isEmpty()) {
			botones.add(boton("Vale", null, 120, null));
			abrir(j, "&lParcela " + p.id(), true, DialogAction.CLOSE, List.of(texto(que)), List.of(), botones, null, 1);
		} else {
			abrir(j, "&lParcela " + p.id(), true, DialogAction.CLOSE, List.of(texto(que)), List.of(), botones, boton("Cerrar", null, 100, null), 1);
		}
	}

	static void dejar(ServerPlayer j, Plano.Parcela p) {
		abrir(
			j, "&c&l¿Dejar la parcela " + p.id() + "?", true, DialogAction.CLOSE,
			List.of(texto("&fSe borra &ctodo lo que hay en ella&f, cofres incluidos.\nNo se puede deshacer ni se devuelven monedas.")), List.of(),
			List.of(boton("&fNo, me la quedo", null, 220, null), boton("&cSí, bórrala", null, 220, orden("/parcela dejar " + p.id() + " confirmar"))), null, 1
		);
	}

	static void calvas(ServerPlayer j) {
		StringBuilder s = new StringBuilder();
		int puesto = 1;
		for (var e : Parcelas.topCalvas()) {
			s.append(puesto == 1 ? "&6&l" : "&f").append(puesto++).append(". ").append(Parcelas.nombre(e.getKey())).append(" &7· &e").append(e.getValue()).append("\n");
		}
		abrir(
			j, "&6&lCazacalvas", true, DialogAction.CLOSE,
			List.of(texto("&7Quién ha dejado sin pelo a más gente"), texto(s.isEmpty() ? "&fNadie ha perdido el pelo todavía." : s.toString().strip())), List.of(),
			List.of(boton("Cerrar", null, 120, null)), null, 1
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
				boton((tiene ? a.rareza().color : "&7") + a.nombre() + (a.clave().equals(c.aura) ? " &a✔" : ""), tiene ? null : "&7Sale en la Calvomática", 220, tiene ? orden("/calvomatica aura " + a.clave()) : null)
			);
		}
		botones.add(boton("&7Ninguna", null, 220, orden("/calvomatica aura ninguna")));
		abrir(j, "&d&lMis auras", true, DialogAction.CLOSE, List.of(), List.of(), botones, boton("Cerrar", null, 100, null), 1);
	}
}
