package gg.calvos.craft;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.contents.PlainTextContents;
import net.minecraft.server.level.ServerPlayer;

/** Quién juega en Bedrock y cómo se le habla: en un móvil no hay ratón ni teclado. */
public final class Bedrock {
	/** De más concreto a más general. */
	private static final Map<Pattern, String> TACTIL = new LinkedHashMap<>();

	static {
		String[][] cambios = {
			{"haz clic (?:derecho )?en mí", "tócame"}, {"hacer clic (?:derecho )?en mí", "tocarme"}, {"haz clic (?:derecho )?en él", "tócalo"}, {"haz clic (?:derecho )?en ella", "tócala"},
			{"haz clic (?:derecho )?en Candela", "toca a Candela"}, {"clic derecho para ponértelo", "mantén pulsada la pantalla para ponértelo"},
			{"haz &e&lclic derecho &f", "&e&ltoca &f"}, {"clic izquierdo", "mantén pulsado"},
			{"haz clic (?:derecho )?en ", "toca "}, {"haz clic(?: derecho)?", "toca"}, {"clic derecho en ", "toca "}, {"clic derecho", "toca"}, {"otro clic", "otro toque"}, {"pulsa Shift", "agáchate"}
		};
		for (String[] c : cambios) {
			TACTIL.put(Pattern.compile(c[0], Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE), c[1]);
		}
	}

	private Bedrock() {
	}

	/** Entran por Floodgate, que les da identificadores que empiezan por ceros. */
	public static boolean es(ServerPlayer j) {
		return j.getUUID().getMostSignificantBits() == 0;
	}

	/** «Haz clic en mí» pasa a ser «Tócame». */
	public static String tactil(String texto) {
		for (var c : TACTIL.entrySet()) {
			texto = c.getKey().matcher(texto).replaceAll(m -> {
				String nuevo = c.getValue();
				return Matcher.quoteReplacement(Character.isUpperCase(m.group().charAt(0)) ? mayuscula(nuevo) : nuevo);
			});
		}
		return texto;
	}

	private static String mayuscula(String texto) {
		int i = texto.startsWith("&e&l") ? 4 : 0;
		return texto.substring(0, i) + Character.toUpperCase(texto.charAt(i)) + texto.substring(i + 1);
	}

	public static Component tactil(Component c) {
		if (!c.getString().toLowerCase().contains("clic") && !c.getString().contains("Shift")) {
			return c;
		}
		MutableComponent m = (c.getContents() instanceof PlainTextContents t ? Component.literal(tactil(t.text())) : c.plainCopy()).setStyle(c.getStyle());
		c.getSiblings().forEach(h -> m.append(tactil(h)));
		return m;
	}
}
