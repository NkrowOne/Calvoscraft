package gg.calvos.craft.juego;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.tree.CommandNode;
import com.mojang.brigadier.tree.RootCommandNode;
import gg.calvos.craft.CalvosCraft;
import java.text.Normalizer;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.permissions.Permissions;

/**
 * Qué comandos ve y puede usar quien no es administrador, de los nuestros, de Minecraft y de los demás mods.
 * Uno nuevo, venga de donde venga, no les sale ni les funciona hasta añadirlo aquí. Los administradores los tienen todos.
 */
public final class Ordenes {
	/** Los que salen al escribir «/», con las partes que sirven a un jugador; sin partes, el comando entero. */
	private static final Map<String, Set<String>> VISIBLES = new HashMap<>();
	/**
	 * Funcionan, pero no salen: abreviaturas, costumbres de otros servidores y la entrada con contraseña.
	 * Aquí no puede ir nada que ejecute un botón: el juego pide confirmación para los comandos que no conoce.
	 */
	private static final Set<String> OCULTOS = Set.of("help", "menu", "p", "spawn", "back", "tell", "w", "login", "register");

	static {
		for (String nombre : new String[] {
			"ayuda", "ivy", "discord",
			"parcela", "amigos", "creativo", "baul",
			"ciudad", "salvaje", "tumba", "noria", "sethome", "home", "homes", "delhome",
			"monedas", "mercado", "misiones", "calvomatica", "calvas",
			"tpa", "tpahere", "tpaccept", "tpdeny", "msg", "r", "mail", "ignore",
			"skin", "sit", "polydex", "audioplayer"
		}) {
			VISIBLES.put(nombre, Set.of());
		}
		VISIBLES.put("polymer", Set.of("creative")); // Los muebles del modo creativo.
		VISIBLES.put("voicechat", Set.of("invite", "join", "leave"));
		VISIBLES.put("account", Set.of("changePassword"));
	}

	private Ordenes() {
	}

	private static boolean admin(CommandSourceStack quien) {
		return quien.permissions().hasPermission(Permissions.COMMANDS_GAMEMASTER);
	}

	/** Si esta parte de un comando va en la lista que recibe el juego de cada jugador. */
	public static boolean ve(CommandNode<?> padre, CommandNode<?> parte, CommandSourceStack quien) {
		if (admin(quien)) {
			return true;
		}
		if (padre instanceof RootCommandNode) {
			return VISIBLES.containsKey(parte.getName());
		}
		Set<String> sirven = VISIBLES.getOrDefault(padre.getName(), Set.of());
		return sirven.isEmpty() || sirven.contains(parte.getName());
	}

	/** Antes de ejecutar lo que ha escrito un jugador. @return si ya está atendido */
	public static boolean atender(ServerPlayer j, CommandSourceStack quien, String raiz, String parte) {
		if (admin(quien)) {
			return false;
		}
		if (raiz.equals("help")) {
			if (j.level().dimension() != CalvosCraft.LIMBO) {
				Ventanas.ayuda(j);
			}
			return true;
		}
		Set<String> sirven = VISIBLES.get(raiz);
		if (sirven == null ? OCULTOS.contains(raiz) : sirven.isEmpty() || parte.isEmpty() || sirven.contains(parte)) {
			return false;
		}
		j.sendSystemMessage(
			Texto.aviso("&cEse comando no existe o no está disponible. Consulta &e/ayuda &fo ").append(Texto.propio("&d[pregunta a Ivy]", Ventanas.IVY, "&7También puedes escribir &e/ivy &7y tu pregunta"))
		);
		return true;
	}

	/** «/sethome» y «/home» a secas usan el mismo lugar que los botones del menú y la guía de la web: el que se llama «casa». */
	private static String conCasa(String orden) {
		String sola = orden.strip();
		return sola.equals("sethome") || sola.equals("home") ? sola + " casa" : orden;
	}

	/** «/Baúl» vale como «/baul»: si no hay ninguno escrito así, se busca sin mayúsculas ni tildes. */
	public static String corregir(CommandDispatcher<?> comandos, String texto) {
		String raiz = texto.split(" ", 2)[0];
		if (comandos.getRoot().getChild(raiz) != null) {
			return conCasa(texto);
		}
		String llana = Normalizer.normalize(raiz.toLowerCase(Locale.ROOT), Normalizer.Form.NFD).replaceAll("\\p{M}+", "");
		return comandos.getRoot().getChild(llana) == null ? texto : conCasa(llana + texto.substring(raiz.length()));
	}
}
