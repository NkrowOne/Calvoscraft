package gg.calvos.craft.juego;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.Message;
import com.mojang.brigadier.ParseResults;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.suggestion.Suggestion;
import com.mojang.brigadier.tree.CommandNode;
import gg.calvos.craft.Bedrock;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentUtils;
import net.minecraft.network.chat.FormattedText;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;
import net.minecraft.network.chat.TextColor;
import net.minecraft.network.chat.contents.PlainTextContents;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.server.level.ServerPlayer;

/**
 * Los errores que escriben Minecraft y los mods, con el mismo aspecto que los nuestros: todo lo que llega en rojo al chat lleva
 * el icono de error y el texto en blanco. Un comando mal escrito se explica en una sola línea, con un botón para corregirlo.
 */
public final class Fallos {
	/** Lo que Minecraft dice de forma confusa. */
	private static final Map<String, String> CLAROS = Map.of(
		"argument.player.unknown", "&fNo se encuentra a ese jugador. Revisa su nombre.",
		"argument.entity.notfound.player", "&fNo hay nadie en línea con ese nombre.",
		"argument.entity.notfound.entity", "&fNo hay nadie en línea ni ninguna criatura que coincida.",
		"command.failed", "&fEl comando ha fallado. Inténtalo de nuevo y, si vuelve a ocurrir, avisa a un administrador.",
		"permissions.requires.player", "&fEste comando solo se puede usar dentro del juego.",
		"argument.pos.unloaded", "&fEse lugar está demasiado lejos y no está cargado. Acércate primero.",
		"argument.pos.outofworld", "&fEse lugar está fuera del mundo."
	);

	private Fallos() {
	}

	/** @return el mensaje, igual si no es un error o si ya lleva nuestro diseño */
	public static Component vestir(Component mensaje) {
		if (nuestro(mensaje) || !enRojo(mensaje)) {
			return mensaje;
		}
		return Component.empty().append(Chat.icono("error", "§c§lCC §7» ")).append(enBlanco(mensaje));
	}

	private static boolean nuestro(Component c) {
		return c.getContents() instanceof TranslatableContents t && t.getKey().startsWith("calvoscraft.") || c.getSiblings().stream().anyMatch(Fallos::nuestro);
	}

	/** Si empieza con una frase en rojo. Una sola palabra no basta: puede ser el nombre de alguien. */
	private static boolean enRojo(Component c) {
		StringBuilder rojo = new StringBuilder();
		c.visit((estilo, texto) -> {
			boolean otro = texto.strip().startsWith("§") ? !texto.strip().startsWith("§c") : !TextColor.RED.equals(estilo.getColor());
			if (otro && !texto.isBlank()) {
				return FormattedText.STOP_ITERATION;
			}
			int corte = texto.indexOf('§', texto.indexOf("§c") + 1);
			rojo.append(corte < 0 ? texto : texto.substring(0, corte));
			return corte < 0 ? Optional.empty() : FormattedText.STOP_ITERATION;
		}, Style.EMPTY);
		return rojo.toString().replace("§c", "").strip().contains(" ");
	}

	private static MutableComponent enBlanco(Component c) {
		MutableComponent m = switch (c.getContents()) {
			case TranslatableContents t when CLAROS.containsKey(t.getKey()) -> Texto.de(CLAROS.get(t.getKey()));
			case TranslatableContents t -> MutableComponent.create(new TranslatableContents(t.getKey(), t.getFallback(), Arrays.stream(t.getArgs()).map(a -> a instanceof Component x ? enBlanco(x) : a).toArray()));
			case PlainTextContents t -> Component.literal(t.text().replace("§c", "§f"));
			default -> c.plainCopy();
		};
		m.setStyle(TextColor.RED.equals(c.getStyle().getColor()) ? c.getStyle().withColor(ChatFormatting.WHITE) : c.getStyle());
		c.getSiblings().forEach(h -> m.append(enBlanco(h)));
		return m;
	}

	/** Antes de ejecutar un comando, si Minecraft no lo entiende. @return si ya se le ha explicado al jugador */
	public static boolean explicar(ServerPlayer j, CommandSourceStack quien, ParseResults<CommandSourceStack> orden, CommandDispatcher<CommandSourceStack> comandos) {
		CommandSyntaxException e = Commands.getParseException(orden);
		if (e == null && orden.getContext().getLastChild().getCommand() != null) {
			return false;
		}
		String texto = orden.getReader().getString();
		if (e == null) {
			// Se entiende todo, pero no está completo.
			String entero = texto.stripTrailing();
			List<String> siguen = opciones(comandos, quien, entero + " ").stream().limit(4).toList();
			MutableComponent falta = Texto.aviso("&cFalta una parte del comando. ");
			j.sendSystemMessage(Bedrock.es(j) ? falta.append(Texto.de(siguen.isEmpty() ? "" : "&fPuede seguir con: &e" + String.join("&f, &e", siguen))) : falta.append(Texto.sugerir("&e[Completarlo]", "/" + entero + " ",
				siguen.isEmpty() ? "&7Haz clic para seguir escribiéndolo" : "&7Puede seguir con: &f" + String.join("&7, &f", siguen))));
			return true;
		}
		String clave = e.getRawMessage() instanceof Component c && c.getContents() instanceof TranslatableContents t ? t.getKey() : "";
		int fin = Math.clamp(e.getCursor(), 0, texto.length()), desde;
		if (fin < texto.length() && texto.charAt(fin) == ' ' && clave.equals("command.unknown.argument")) {
			desde = fin + 1; // Lo que sobra va después del espacio.
		} else {
			desde = texto.lastIndexOf(' ', Math.max(0, fin - (fin == texto.length() || texto.charAt(fin) == ' ' ? 1 : 0))) + 1;
		}
		int hasta = texto.indexOf(' ', desde);
		String palabra = texto.substring(desde, hasta < 0 ? texto.length() : hasta), antes = texto.substring(0, desde), despues = hasta < 0 ? "" : texto.substring(hasta);
		String cerca = palabra.isBlank() ? null : Ordenes.parecido(palabra.replaceFirst("^minecraft:", ""), opciones(comandos, quien, antes));
		String motivo = palabra.isBlank() ? "Falta una parte del comando." : desde == 0 ? "El comando «/" + Escritura.limpio(palabra) + "» no existe." : motivo(e.getRawMessage(), "«" + Escritura.limpio(palabra) + "»");
		MutableComponent aviso;
		if (motivo != null) {
			aviso = Texto.aviso("&c" + motivo + " ");
		} else {
			// Lo menos frecuente lo explica Minecraft, en el idioma del jugador.
			Component suyo = ComponentUtils.fromMessage(e.getRawMessage());
			aviso = Component.empty().append(Chat.icono("error", "§c§lCC §7» ")).append(Component.empty().withStyle(ChatFormatting.WHITE).append(suyo).append(suyo.getString().endsWith(".") ? " " : ". "));
		}
		if (cerca != null) {
			String buena = "/" + antes + cerca + despues;
			aviso.append(Texto.de("&f¿Querías escribir ")).append(Texto.sugerir("&e[" + (buena.length() > 40 ? cerca : buena) + "]", buena, "&7Haz clic para escribirlo")).append(Texto.de("&f?"));
		} else if (!Bedrock.es(j)) {
			aviso.append(Texto.sugerir("&e[Corregirlo]", "/" + texto, "&7Haz clic para volver a escribirlo"));
		}
		j.sendSystemMessage(aviso);
		return true;
	}

	/** Por qué no vale una palabra de un comando, o null si no es de los casos habituales. */
	private static String motivo(Message mensaje, String palabra) {
		if (!(mensaje instanceof Component c && c.getContents() instanceof TranslatableContents t)) {
			return null;
		}
		String clave = t.getKey();
		if (clave.matches("argument\\.(integer|long|float|double)\\.(low|big)")) {
			return "El número " + (clave.endsWith("low") ? "más bajo" : "más alto") + " que se admite aquí es " + t.getArgs()[0] + ".";
		}
		if (clave.matches("parsing\\.(int|long|float|double)\\..*")) {
			return "En lugar de " + palabra + " va un número.";
		}
		return switch (clave) {
			case "command.unknown.command", "command.unknown.argument", "command.expected.separator" -> "No existe " + palabra + ".";
			case "argument.item.id.invalid" -> "El objeto " + palabra + " no existe.";
			case "argument.block.id.invalid" -> "El bloque " + palabra + " no existe.";
			case "argument.gamemode.invalid" -> "El modo de juego " + palabra + " no existe.";
			case "argument.enum.invalid", "argument.id.unknown", "argument.resource.not_found", "argument.resource_or_id.failed_to_parse" -> "Aquí no vale " + palabra + ".";
			case "parsing.bool.invalid", "parsing.bool.expected" -> "En lugar de " + palabra + " va «true» o «false».";
			case "argument.time.invalid_unit" -> "En " + palabra + ", la unidad de tiempo no es correcta: usa d, s o t.";
			default -> null;
		};
	}

	/** Lo que se puede escribir en ese punto del comando. */
	private static List<String> opciones(CommandDispatcher<CommandSourceStack> comandos, CommandSourceStack quien, String hasta) {
		var leido = comandos.parse(hasta, quien);
		var hay = comandos.getCompletionSuggestions(leido).getNow(null);
		if (hay == null) {
			return List.of();
		}
		// Brigadier sugiere también lo que esa persona no puede usar: a uno de Java que escribe «/java», que es de Bedrock, le proponía «/java».
		CommandNode<CommandSourceStack> padre = leido.getContext().findSuggestionContext(hasta.length()).parent;
		return hay.getList().stream().map(Suggestion::getText).filter(s -> padre.getChild(s) == null || padre.getChild(s).canUse(quien)).map(s -> s.replaceFirst("^minecraft:", "")).distinct().toList();
	}
}
