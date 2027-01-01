package gg.calvos.craft.juego;

import gg.calvos.craft.red.LugaresPayload;
import java.util.Arrays;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.contents.PlainTextContents;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.server.level.ServerPlayer;

/**
 * Los sitios que se comparten desde el mapa llegan al chat en clave («xaero-waypoint:Mina:M:0:64:20:4:false:0:Internal-overworld-waypoints»).
 * Aquí se escriben para que los entienda cualquiera, también en Bedrock y en Discord, con un botón para quien lleva el mapa.
 */
final class SitioCompartido {
	private static final String CLAVE = "xaero-waypoint:";
	private static final Pattern PARTES = Pattern.compile("xaero-waypoint:([^:]{1,64}):([^:]{1,12}):(-?\\d{1,8}):(-?\\d{1,5}|~):(-?\\d{1,8}):(\\d{1,2}):(true|false):(-?\\d{1,3}):([\\w%$^/.\\-]{1,80})");
	private static final Map<String, String> MUNDOS = Map.of("overworld", "mundo superior", "the_nether", "Nether", "the_end", "End");

	private SitioCompartido() {
	}

	static Component vestir(ServerPlayer j, Component c) {
		return c.getString().contains(CLAVE) ? cambiar(j, c) : c;
	}

	private static MutableComponent cambiar(ServerPlayer j, Component c) {
		MutableComponent m;
		if (c.getContents() instanceof PlainTextContents t && PARTES.matcher(t.text().strip()).matches()) {
			m = sitio(j, t.text().strip());
		} else if (c.getContents() instanceof TranslatableContents t) {
			Object[] a = Arrays.stream(t.getArgs()).map(x -> x instanceof Component h ? cambiar(j, h) : x instanceof String s ? cambiar(j, Component.literal(s)) : x).toArray();
			m = MutableComponent.create(new TranslatableContents(t.getKey(), t.getFallback(), a));
		} else {
			m = c.plainCopy();
		}
		m.withStyle(s -> s.applyTo(c.getStyle()));
		c.getSiblings().forEach(h -> m.append(cambiar(j, h)));
		return m;
	}

	private static MutableComponent sitio(ServerPlayer j, String clave) {
		Matcher p = PARTES.matcher(clave);
		p.matches();
		MutableComponent m = Component.empty().append("Sitio compartido: ").append(Component.literal(nombre(p)).withColor(0xFFD76A)).append(" (" + donde(p) + ")");
		if (ServerPlayNetworking.canSend(j, LugaresPayload.TYPE)) {
			m.append(" ").append(Component.literal("[Guardar]").withStyle(s -> s.withColor(0x7CEBA0)
				.withClickEvent(new ClickEvent.RunCommand("/xaero_waypoint_add:" + clave.substring(CLAVE.length())))
				.withHoverEvent(new HoverEvent.ShowText(Component.literal("Guardar en tu mapa")))));
		}
		return m;
	}

	static boolean es(String t) {
		return PARTES.matcher(t.strip()).matches();
	}

	/** Lo mismo, sin colores ni botón. Si no es un sitio, el texto tal cual. */
	static String escrito(String t) {
		Matcher p = PARTES.matcher(t == null ? "" : t.strip());
		return p.matches() ? "Sitio compartido: " + nombre(p) + " (" + donde(p) + ")" : t;
	}

	private static String nombre(Matcher p) {
		return p.group(1).replace("^col^", ":");
	}

	private static String donde(Matcher p) {
		String mundo = null;
		if (p.group(9).startsWith("Internal-")) {
			String resto = p.group(9).substring("Internal-".length());
			mundo = MUNDOS.get(resto.replaceAll("[-/$].*", ""));
		}
		return "X " + p.group(3) + (p.group(4).equals("~") ? "" : " Y " + p.group(4)) + " Z " + p.group(5) + (mundo == null ? "" : ", " + mundo);
	}
}
