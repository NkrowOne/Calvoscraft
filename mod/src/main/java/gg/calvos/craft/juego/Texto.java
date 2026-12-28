package gg.calvos.craft.juego;

import java.net.URI;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;

/** Textos con códigos «&» para no escribir componentes a mano. */
public final class Texto {
	/** Insignia del logo en la fuente del paquete de recursos. */
	public static final String INSIGNIA = "\uE001";
	public static final String LOGO = "\uE000";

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
				raiz.append(Component.literal(tramo.toString()).setStyle(estilo));
				tramo.setLength(0);
			}
			estilo = "klmno".indexOf(Character.toLowerCase(texto.charAt(i + 1))) < 0 ? Style.EMPTY.applyFormat(f) : estilo.applyFormat(f);
			i++;
		}
		if (!tramo.isEmpty()) {
			raiz.append(Component.literal(tramo.toString()).setStyle(estilo));
		}
		return raiz;
	}

	public static MutableComponent aviso(String texto) {
		return Component.literal(INSIGNIA + " ").append(de(texto));
	}

	public static MutableComponent boton(String texto, String comando, String ayuda) {
		return de(texto).withStyle(s -> s.withClickEvent(new ClickEvent.RunCommand(comando)).withHoverEvent(new HoverEvent.ShowText(de(ayuda))));
	}

	public static MutableComponent sugerir(String texto, String comando, String ayuda) {
		return de(texto).withStyle(s -> s.withClickEvent(new ClickEvent.SuggestCommand(comando)).withHoverEvent(new HoverEvent.ShowText(de(ayuda))));
	}

	public static MutableComponent enlace(String texto, String url) {
		return de(texto).withStyle(s -> s.withClickEvent(new ClickEvent.OpenUrl(URI.create(url))).withHoverEvent(new HoverEvent.ShowText(de("&7" + url))));
	}
}
