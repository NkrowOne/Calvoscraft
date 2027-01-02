package gg.calvos.craft.juego;

import gg.calvos.craft.Precio;
import java.net.URI;
import java.util.Optional;
import java.util.stream.Stream;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FontDescription;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;
import net.minecraft.network.chat.TextColor;
import net.minecraft.network.chat.contents.objects.AtlasSprite;
import net.minecraft.resources.Identifier;

/** Textos con códigos «&» para no escribir componentes a mano. */
public final class Texto {

	private Texto() {
	}

	public static MutableComponent de(String texto) {
		MutableComponent raiz = Component.empty();
		Style estilo = Style.EMPTY;
		StringBuilder tramo = new StringBuilder();
		for (int i = 0; i < texto.length(); i++) {
			char c = texto.charAt(i);
			ChatFormatting f = c == '&' && i + 1 < texto.length() ? ChatFormatting.getByCode(texto.charAt(i + 1)) : null;
			if (f == null) {
				tramo.append(c);
				continue;
			}
			if (!tramo.isEmpty()) {
				poner(raiz, tramo.toString(), estilo);
				tramo.setLength(0);
			}
			estilo = "klmno".indexOf(Character.toLowerCase(texto.charAt(i + 1))) < 0 ? Style.EMPTY.applyFormat(f) : estilo.applyFormat(f);
			i++;
		}
		if (!tramo.isEmpty()) {
			poner(raiz, tramo.toString(), estilo);
		}
		return raiz;
	}

	private static void poner(MutableComponent raiz, String tramo, Style estilo) {
		Precio.repartir(tramo, t -> raiz.append(Component.literal(t).setStyle(estilo)), n -> raiz.append(monedas(n, estilo)));
	}

	/** Una cantidad: la moneda y el número en amarillo. En rojo o en negro, que ya dicen algo, conserva su color. */
	private static Component monedas(String cuantas, Style estilo) {
		TextColor c = estilo.getColor();
		boolean suyo = c != null && Stream.of(ChatFormatting.RED, ChatFormatting.DARK_RED, ChatFormatting.BLACK).map(TextColor::fromLegacyFormat).anyMatch(c::equals);
		Component moneda = Component.literal(String.valueOf(Precio.MONEDA)).withStyle(s -> s.withColor(0xFFFFFF).withBold(false).withFont(FontDescription.DEFAULT));
		return Component.translatableWithFallback(Precio.CLAVE, cuantas.matches("[+-]?1") ? "%s moneda" : "%s monedas", Component.literal(cuantas), moneda).setStyle(suyo ? estilo : estilo.withColor(ChatFormatting.YELLOW));
	}

	/** El logo dibujado; si el jugador no ha cargado los gráficos del servidor, en letras. */
	public static MutableComponent logo() {
		return Component.translatableWithFallback("calvoscraft.logo", "§6§lCALVOS§f§lCRAFT");
	}

	/** El logo de las ventanas de la cuenta. */
	static MutableComponent logoMenor() {
		return Component.translatableWithFallback("calvoscraft.logo_menor", "§6§lCALVOS§f§lCRAFT");
	}

	/** La señal de peligro, enorme, de las ventanas que lo borran todo. */
	static MutableComponent alerta() {
		return Component.translatableWithFallback("calvoscraft.alerta", "§c§l⚠ ATENCIÓN ⚠");
	}

	/** El logo para los títulos del juego, que salen cuatro veces más grandes. */
	public static MutableComponent titulo() {
		return Component.translatableWithFallback("calvoscraft.titulo", "§6§lCALVOS§f§lCRAFT");
	}

	/** Desde cinco cifras, con un espacio entre los millares: 15 000. */
	public static String numero(int n) {
		return n < 10000 ? String.valueOf(n) : grupos(n);
	}

	private static String grupos(int n) {
		return n < 1000 ? String.valueOf(n) : grupos(n / 1000) + " " + String.format("%03d", n % 1000);
	}

	/** Un aviso del servidor en el chat. El color con el que empieza elige el icono: rojo, algo no se puede hacer; verde, ha salido bien. */
	public static MutableComponent aviso(String texto) {
		if (texto.startsWith("&c")) {
			// El rojo ya lo lleva el icono: en blanco se lee mejor.
			return Component.empty().append(Chat.icono("error", "§c§lCC §7» ")).append(de(texto.replace("&c", "&f")));
		}
		return Component.empty().append(Chat.icono(texto.startsWith("&a") ? "hecho" : "aviso", "§6§lCC §7» ")).append(de(texto));
	}

	/** Un aviso para todos que se destaca con una banda de color. @param cual su icono: evento, obra, lugar, novedades, consejo (sin banda) o reinicio (ver {@link Chat}) */
	static MutableComponent destacado(String cual, String texto) {
		return Component.empty().append(Chat.icono(cual, "§6§lCC §7» ")).append(de(texto));
	}

	/** Lo que explica algo a quien juega, sin ser un aviso: una (i) azul. */
	static MutableComponent info(String texto) {
		return Component.empty().append(Chat.icono("info", "§9§l(i) §r")).append(de(texto));
	}

	/** Una corona posada en el centro de un botón y un resplandor a su alrededor. Va detrás de su texto y está medida para «Descargar CalvosCraft Launcher» en negrita: ver generar_recursos.py. */
	static MutableComponent corona() {
		return Component.translatableWithFallback("calvoscraft.corona", "").withStyle(Style::withoutShadow);
	}

	/** Un destello que se enciende y se apaga despacio. Hay dos, que no coinciden. */
	static MutableComponent destello(int cual) {
		return Component.object(new AtlasSprite(AtlasSprite.DEFAULT_ATLAS.withPath("gui"), Identifier.fromNamespaceAndPath("calvoscraft", "destello_" + cual)), Component.empty()).withStyle(Style::withoutShadow);
	}

	public static MutableComponent boton(String texto, String comando, String ayuda) {
		return de(texto).withStyle(s -> s.withClickEvent(new ClickEvent.RunCommand(comando)).withHoverEvent(new HoverEvent.ShowText(de(ayuda))));
	}

	/** Un botón del chat que atiende {@link Acceso#pulsar}. */
	static MutableComponent propio(String texto, Identifier boton, String ayuda) {
		return de(texto).withStyle(s -> s.withClickEvent(new ClickEvent.Custom(boton, Optional.empty())).withHoverEvent(new HoverEvent.ShowText(de(ayuda))));
	}

	public static MutableComponent sugerir(String texto, String comando, String ayuda) {
		return de(texto).withStyle(s -> s.withClickEvent(new ClickEvent.SuggestCommand(comando)).withHoverEvent(new HoverEvent.ShowText(de(ayuda))));
	}

	public static MutableComponent enlace(String texto, String url) {
		return de(texto).withStyle(s -> s.withClickEvent(new ClickEvent.OpenUrl(URI.create(url))).withHoverEvent(new HoverEvent.ShowText(de("&7" + url))));
	}
}
