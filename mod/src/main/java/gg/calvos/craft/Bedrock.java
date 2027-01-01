package gg.calvos.craft;

import com.mojang.authlib.GameProfile;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.UnaryOperator;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.fabricmc.fabric.api.networking.v1.context.PacketContext;
import net.minecraft.ChatFormatting;
import net.minecraft.network.Connection;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.contents.PlainTextContents;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;

/** Quién juega en Bedrock y cómo se le habla: en un móvil no hay ratón ni teclado. */
public final class Bedrock {
	/** De más concreto a más general. */
	private static final Map<Pattern, String> TACTIL = new LinkedHashMap<>();
	private static final PacketContext.Key<Boolean> UNIDA = PacketContext.key(Identifier.fromNamespaceAndPath(CalvosCraft.ID, "bedrock_unida"));
	private static ServerPlayer entrando;
	private static boolean entraUnida;

	static {
		String clic = "mantén el clic derecho ", mira = "toca la pantalla y mira más arriba o más abajo para cambiar de ";
		String[][] cambios = {
			{clic + "(?:para pasar el arco |para soplar )?y mueve el ratón arriba y abajo para cambiar de nota", mira + "nota"}, {"al usarlo se despliega delante de ti, con su banqueta\\. Toca notas y acordes con el teclado", mira + "nota"},
			{clic + "y mueve el ratón arriba y abajo para rasguear\\. Los números y la rueda cambian de acorde", mira + "acorde"}, {"acordes con distorsión y solos: " + clic + "y mueve el ratón arriba y abajo", "acordes con distorsión: " + mira + "acorde"},
			{clic + "y mueve el ratón arriba y abajo(?:: cada movimiento es un golpe)?\\. Con la mano quieta, (?:redobla|los dedos redoblan)", "cada toque en la pantalla es un golpe"}, {"haz clic derecho para golpearlo y mantenlo pulsado para que siga sonando", "cada toque en la pantalla es un golpe"},
			{clic + "y agítalo con el ratón", "toca la pantalla para agitarlo"}, {clic + "y agítalas con el ratón arriba y abajo", "toca la pantalla para agitarlas"}, {clic + "y agítala con el ratón", "toca la pantalla para agitarla"},
			{"un clic sin moverlo es una palmada en el parche", "si miras muy arriba o muy abajo, das una palmada en el parche"}, {"pita mientras mantienes el clic derecho", "toca la pantalla para pitar"},
			{"apunta y haz &e&lclic derecho", "&e&ltoca &fla cabeza"},
			{"haz clic (?:derecho )?en mí", "tócame"}, {"hacer clic (?:derecho )?en mí", "tocarme"}, {"haz clic (?:derecho )?en él", "tócalo"}, {"haz clic (?:derecho )?en ella\\b", "tócala"},
			{"haz clic (?:derecho )?en ellos", "tócalos"}, {"haz clic (?:derecho )?en alguien", "toca a alguien"}, {"haz clic (?:derecho )?en Candela", "toca a Candela"}, {"clic derecho para ponértelo", "mantén pulsada la pantalla para ponértelo"},
			{"haz &e&lclic derecho &f", "&e&ltoca &f"}, {"clic izquierdo", "mantén pulsado"},
			{"hacer clic (?:derecho )?en ", "tocar "}, {"haz clic (?:derecho )?en ", "toca "}, {"haz clic(?: derecho)?", "toca"}, {"clic derecho en ", "toca "}, {"clic derecho", "toca"}, {"otro clic", "otro toque"}, {"un clic", "un toque"}, {"haciendo clic con", "tocándola con"}, {"clic con ", "toca con "}, {"pulsa Shift", "agáchate"}
		};
		for (String[] c : cambios) {
			TACTIL.put(Pattern.compile(c[0], Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE), c[1]);
		}
	}

	private Bedrock() {
	}

	/**
	 * Entran por Floodgate, que les da identificadores que empiezan por ceros. Quien ha unido su cuenta a la de Java (ver Cuentas) entra
	 * con el identificador de esta: entonces lo dice su conexión, que es lo único que no puede imitar alguien que use el mismo nombre.
	 */
	public static boolean es(ServerPlayer j) {
		return j.getUUID().getMostSignificantBits() == 0 || (j.connection == null ? j == entrando && entraUnida : unida(j.connection.getPacketContext()));
	}

	public static boolean es(PacketContext quien) {
		GameProfile perfil = quien.get(PacketContext.GAME_PROFILE);
		return perfil != null && perfil.id().getMostSignificantBits() == 0 || unida(quien);
	}

	private static boolean unida(PacketContext quien) {
		return quien.get(UNIDA) == Boolean.TRUE;
	}

	/** Se llama una vez, antes de que nadie pueda preguntar por esta conexión. */
	public static void marcarUnida(Connection conexion) {
		conexion.getPacketContext().set(UNIDA, true);
	}

	/** Mientras un jugador entra en el mundo todavía no tiene su conexión, y EasyAuth ya pregunta de dónde viene. */
	public static void alEntrar(ServerPlayer j, Connection conexion, Runnable entra) {
		entrando = j;
		entraUnida = unida(conexion.getPacketContext());
		try {
			entra.run();
		} finally {
			entrando = null;
		}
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
		MutableComponent m = (c.getContents() instanceof PlainTextContents t ? Component.literal(tactil(t.text())) : dentro(c, Bedrock::tactil)).setStyle(c.getStyle());
		c.getSiblings().forEach(h -> m.append(tactil(h)));
		return m;
	}

	/** Lo que dice un vecino va dentro de una plantilla (ver Chat.vecino): el cambio se aplica también ahí. */
	private static MutableComponent dentro(Component c, UnaryOperator<Component> cambio) {
		if (c.getContents() instanceof TranslatableContents t && t.getArgs().length > 0) {
			Object[] partes = Arrays.stream(t.getArgs()).map(a -> a instanceof Component x ? cambio.apply(x) : a).toArray();
			return MutableComponent.create(new TranslatableContents(t.getKey(), t.getFallback(), partes));
		}
		return c.plainCopy();
	}

	/** En el chat de Bedrock no se puede pulsar nada: cada botón entre corchetes se convierte en el comando que hay que escribir. */
	public static Component chat(Component mensaje) {
		return tactil(escrito(mensaje, mensaje.getString()));
	}

	private static Component escrito(Component c, String entero) {
		String texto = c.getString().strip();
		if (c.getStyle().getClickEvent() != null && texto.startsWith("[") && texto.endsWith("]")) {
			String que = texto.substring(1, texto.length() - 1), orden = orden(c.getStyle().getClickEvent());
			if (orden == null) {
				return c;
			}
			// Si el mensaje ya dice qué escribir, o el botón es el propio comando, no se repite.
			if (entero.replace(texto, "").contains(orden)) {
				return Component.empty();
			}
			Component comando = Component.literal(orden).withStyle(ChatFormatting.YELLOW);
			return que.equals(orden) ? comando : Component.empty().append(Component.literal(que + ": ").withStyle(ChatFormatting.WHITE)).append(comando);
		}
		// La negrita de Bedrock es la misma letra dibujada dos veces: a este tamaño sale borrosa.
		MutableComponent m = dentro(c, x -> escrito(x, entero)).setStyle(c.getStyle().withBold(null));
		c.getSiblings().forEach(h -> m.append(escrito(h, entero)));
		return m;
	}

	private static String orden(ClickEvent e) {
		return switch (e) {
			case ClickEvent.RunCommand r -> r.command().startsWith("/") ? r.command() : "/" + r.command();
			case ClickEvent.SuggestCommand s -> s.command().strip();
			case ClickEvent.OpenUrl u -> u.uri().toString();
			case ClickEvent.Custom p when p.id().getPath().equals("ivy") -> "/ivy";
			case ClickEvent.Custom p when p.id().getPath().equals("baul") -> "/baul";
			default -> null;
		};
	}
}
