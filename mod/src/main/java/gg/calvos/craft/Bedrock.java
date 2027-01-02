package gg.calvos.craft;

import com.mojang.authlib.GameProfile;
import gg.calvos.craft.juego.AvisosBedrock;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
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
		String clic = "mantén el clic derecho ", mira = ". Con mando o ratón, mira más arriba o más abajo para cambiar de ";
		String notas = "toca la pantalla y salen ocho teclas, una por nota" + mira + "nota", acordes = "toca la pantalla y salen ocho teclas, una por acorde" + mira + "acorde", golpes = "toca la pantalla y salen sus teclas, una por golpe", dos = "toca la pantalla y salen sus dos teclas, una ";
		String[][] cambios = {
			{clic + "(?:para pasar el arco |para soplar )?y mueve el ratón arriba y abajo para cambiar de nota", notas}, {"al usarlo se despliega delante de ti, con su banqueta\\. Toca notas y acordes con el teclado", notas}, {" La mano izquierda te acompaña al compás\\.", ""},
			{"al usarlo salen sus teclas: toca con el teclado o con el ratón\\. Tiene cuatro sonidos: piano eléctrico, solista, órgano y cuerdas", notas},
			{clic + "y mueve el ratón arriba y abajo para rasguear\\. Los números y la rueda cambian de acorde", acordes}, {"acordes con distorsión y solos: " + clic + "y mueve el ratón arriba y abajo", "acordes con distorsión: " + acordes},
			{clic + "y mueve el ratón arriba y abajo(?:: cada movimiento es un golpe)?\\. Con la mano quieta, (?:redobla|los dedos redoblan)", golpes}, {"haz clic derecho para golpearlo y mantenlo pulsado para que siga sonando", dos + "suave y otra fuerte"},
			{clic + "y agítalo con el ratón", dos + "suave y otra fuerte"}, {clic + "y agítalas con el ratón arriba y abajo", dos + "por mano"}, {clic + "y agítala con el ratón\\. Un clic sin moverlo es una palmada en el parche", golpes + ". Con mando o ratón, mira muy arriba o muy abajo para dar una palmada en el parche"},
			{"pita mientras mantienes el clic derecho", dos + "de pitido corto y otra de pitido largo"},
			{"apunta y haz &e&lclic derecho", "&e&ltoca &fla cabeza"},
			{"haz clic (?:derecho )?en mí", "tócame"}, {"hacer clic (?:derecho )?en mí", "tocarme"}, {"haz clic (?:derecho )?en él", "tócalo"}, {"haz clic (?:derecho )?en ella\\b", "tócala"},
			{"haz clic (?:derecho )?en ellos", "tócalos"}, {"haz clic (?:derecho )?en alguien", "toca a alguien"}, {"haz clic (?:derecho )?en Candela", "toca a Candela"}, {"clic derecho para ponértelo", "mantén pulsada la pantalla para ponértelo"},
			{"haz &e&lclic derecho &f", "&e&ltoca &f"}, {"clic izquierdo", "mantén pulsado"},
			{"haciendo clic (?:derecho )?en ella\\b", "tocándola"}, {"haciendo clic (?:derecho )?en él\\b", "tocándolo"}, {"haciendo clic (?:derecho )?en ", "tocando "},
			{"hacer clic (?:derecho )?en ", "tocar "}, {"haz clic (?:derecho )?en ", "toca "}, {"haz clic(?: derecho)?", "toca"}, {"clic derecho en ", "toca "}, {"clic derecho para tocar", "toca la pantalla para que suene"}, {"clic derecho", "toca"}, {"otro clic", "otro toque"}, {"un clic", "un toque"}, {"cada clic", "cada toque"}, {"por clic", "por toque"}, {"haciendo clic con", "tocándola con"}, {"clic con ", "toca con "}, {"pulsa Shift", "agáchate"}
		};
		for (String[] c : cambios) {
			TACTIL.put(Pattern.compile(c[0], Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE), c[1]);
		}
	}

	/** Desde qué se juega en Bedrock. Se manda por su número de orden: no cambiarlo. Los dibujos, en herramientas/aparatos_bedrock.py. */
	public enum Aparato {
		OTRO("bedrock"), MOVIL("bedrock_movil"), CONSOLA("bedrock_consola"), ORDENADOR("bedrock_ordenador");

		public static final Aparato[] TODOS = values();
		public final String dibujo;

		Aparato(String dibujo) {
			this.dibujo = dibujo;
		}
	}

	/** Lo pone {@link gg.calvos.craft.red.ExtensionGeyser}: aquí no se puede nombrar a Geyser, que puede faltar. */
	public static volatile Function<UUID, Aparato> aparatos = j -> Aparato.OTRO;

	private Bedrock() {
	}

	/** Lo que dice su propio juego al entrar, o null si no es de Bedrock. */
	public static Aparato aparato(ServerPlayer j) {
		return es(j) ? aparatos.apply(j.getUUID()) : null;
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

	/** «Haz clic en mí» pasa a ser «Tócame», y el punto medio, un guion: con la letra de Bedrock apenas se ve. */
	public static String tactil(String texto) {
		for (var c : TACTIL.entrySet()) {
			texto = c.getKey().matcher(texto).replaceAll(m -> {
				String nuevo = c.getValue();
				return Matcher.quoteReplacement(Character.isUpperCase(m.group().charAt(0)) ? mayuscula(nuevo) : nuevo);
			});
		}
		return texto.replace('·', '-');
	}

	private static String mayuscula(String texto) {
		int i = texto.startsWith("&e&l") ? 4 : 0;
		return texto.substring(0, i) + Character.toUpperCase(texto.charAt(i)) + texto.substring(i + 1);
	}

	public static Component tactil(Component c) {
		String entero = c.getString();
		if (!entero.toLowerCase().contains("clic") && !entero.contains("Shift") && !entero.contains("teclado") && !entero.contains("·")) {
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

	/**
	 * En el chat de Bedrock no se puede pulsar nada: los botones entre corchetes se eligen agachándose y abriendo el inventario (AvisosBedrock).
	 * Los que no ejecutan nada, o si aún no se puede hacer ese gesto, se convierten en lo que hay que escribir.
	 */
	public static Component chat(ServerPlayer j, Component mensaje) {
		List<AvisosBedrock.Boton> botones = new ArrayList<>();
		if (AvisosBedrock.puede(j)) {
			reunir(mensaje, botones);
			if (!botones.isEmpty()) {
				AvisosBedrock.delChat(j, sinBotones(mensaje), botones);
			}
		}
		return tactil(escrito(mensaje, mensaje.getString(), botones.isEmpty() ? null : new int[] {botones.size()}));
	}

	private static boolean esBoton(Component c, String texto) {
		return c.getStyle().getClickEvent() != null && texto.startsWith("[") && texto.endsWith("]");
	}

	/** Lo que se ejecuta al pulsarlo, o null: lo que solo se escribe o abre una web no se puede elegir con el gesto. */
	private static String seElige(Component c, String texto) {
		String orden = esBoton(c, texto) && !(c.getStyle().getClickEvent() instanceof ClickEvent.SuggestCommand) && !(c.getStyle().getClickEvent() instanceof ClickEvent.OpenUrl) ? orden(c.getStyle().getClickEvent()) : null;
		return orden == null || texto.equals("[" + orden + "]") ? null : orden;
	}

	private static void reunir(Component c, List<AvisosBedrock.Boton> botones) {
		String texto = c.getString().strip(), orden = seElige(c, texto);
		if (orden != null) {
			botones.add(new AvisosBedrock.Boton(texto.substring(1, texto.length() - 1), orden));
			return;
		}
		dentro(c, x -> {
			reunir(x, botones);
			return x;
		});
		c.getSiblings().forEach(h -> reunir(h, botones));
	}

	private static Component sinBotones(Component c) {
		if (seElige(c, c.getString().strip()) != null) {
			return Component.empty();
		}
		MutableComponent m = dentro(c, Bedrock::sinBotones).setStyle(c.getStyle());
		c.getSiblings().forEach(h -> m.append(sinBotones(h)));
		return m;
	}

	/** @param faltan los botones que quedan por escribir de los que se eligen con el gesto, o null si no se puede */
	private static Component escrito(Component c, String entero, int[] faltan) {
		String texto = c.getString().strip();
		if (esBoton(c, texto)) {
			String que = texto.substring(1, texto.length() - 1), orden = orden(c.getStyle().getClickEvent());
			if (faltan != null && seElige(c, texto) != null) {
				// «Aceptar, Rechazar: agáchate y abre el inventario».
				MutableComponent nombre = Component.empty().append(Component.literal(que + (--faltan[0] > 0 ? "," : ": ")).withStyle(ChatFormatting.WHITE));
				return faltan[0] > 0 ? nombre : nombre.append(Component.literal("agáchate y abre el inventario").withStyle(ChatFormatting.YELLOW));
			}
			if (orden == null) {
				return c;
			}
			// Si el mensaje ya dice qué escribir, o el botón es el propio comando, no se repite.
			// Entero: en «/casaa» no está dicho «/casa», que es justo lo que se propone.
			if (Pattern.compile("(?<![\\w/])" + Pattern.quote(orden) + "(?!\\w)").matcher(entero.replace(texto, "")).find()) {
				return Component.empty();
			}
			Component comando = Component.literal(orden).withStyle(ChatFormatting.YELLOW);
			return que.equals(orden) ? comando : Component.empty().append(Component.literal(que + ": ").withStyle(ChatFormatting.WHITE)).append(comando);
		}
		// La negrita de Bedrock es la misma letra dibujada dos veces: a este tamaño sale borrosa.
		MutableComponent m = dentro(c, x -> escrito(x, entero, faltan)).setStyle(c.getStyle().withBold(null));
		c.getSiblings().forEach(h -> m.append(escrito(h, entero, faltan)));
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
