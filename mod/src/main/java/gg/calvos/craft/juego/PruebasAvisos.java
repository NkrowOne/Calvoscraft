package gg.calvos.craft.juego;

import static net.minecraft.commands.Commands.literal;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import gg.calvos.craft.red.AvisoPayload;
import gg.calvos.craft.red.PeticionPayload;
import java.util.List;
import java.util.UUID;
import java.util.function.Consumer;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.server.level.ServerPlayer;

/**
 * PROVISIONAL: /pruebaaviso, solo para administradores, enseña cada tarjeta a quien lo escribe para verla en un Bedrock de verdad.
 * Se quita con su línea de CalvosCraft y {@link Juegos#probarVotacion}.
 */
public final class PruebasAvisos {
	private static final List<String> TODAS = List.of("viaje:prueba", "sitio:prueba", Concurso.TARJETA, Votacion.TARJETA, "lugar:prueba", "tesoro", "recordatorio");

	private PruebasAvisos() {
	}

	public static void registrar(CommandDispatcher<CommandSourceStack> d) {
		var orden = literal("pruebaaviso").requires(Ordenes::admin);
		parte(orden, "peticion", j -> peticion(j, "viaje:prueba", "", "Teletransporte", "Calvito", "Quiere venir a tu posición.", 60));
		parte(orden, "votacion", Juegos::probarVotacion);
		parte(orden, "lugar", PruebasAvisos::lugar);
		parte(orden, "recordatorio", Recordatorio::probar);
		parte(orden, "varias", j -> {
			peticion(j, "viaje:prueba", "", "Teletransporte", "Calvito", "Quiere venir a tu posición.", 60);
			peticion(j, "sitio:prueba", "", "Sitio del mapa", "Casa de Calvito", "Te envía un sitio, a 240 bloques.", 45);
			peticion(j, Concurso.TARJETA, "concurso", "Concurso de construcción", "Un castillo", "Participa y gana hasta ¤500. Es el tema del concurso de construcción: constrúyelo en tu parcela.", 90);
			lugar(j);
		});
		parte(orden, "quitar", j -> TODAS.forEach(id -> {
			Peticiones.quitar(j, id);
			AvisosBedrock.quitar(j, id);
		}));
		d.register(orden);
	}

	private static void parte(com.mojang.brigadier.builder.LiteralArgumentBuilder<CommandSourceStack> orden, String nombre, Consumer<ServerPlayer> hace) {
		orden.then(literal(nombre).executes((CommandContext<CommandSourceStack> c) -> {
			hace.accept(jugador(c));
			return 1;
		}));
	}

	private static ServerPlayer jugador(CommandContext<CommandSourceStack> c) throws CommandSyntaxException {
		return c.getSource().getPlayerOrException();
	}

	/** Al contestarla solo se lee en el chat qué se ha elegido. */
	private static void peticion(ServerPlayer j, String id, String figura, String apartado, String titulo, String detalle, int segundos) {
		String cuenta = "/tellraw @s \"Prueba: " + titulo + ", ";
		Peticiones.mostrar(j, new PeticionPayload(id, figura, figura.isEmpty() ? new UUID(0, 1) : null, apartado, titulo, detalle, "Aceptar", "Rechazar", segundos * 20, segundos * 20), cuenta + "aceptada\"", cuenta + "rechazada\"");
	}

	private static void lugar(ServerPlayer j) {
		Peticiones.avisar(j, new AvisoPayload("lugar:prueba", "descubre", "Lugar descubierto · 3 de 13", "Mercado", "+¤25", "Candela compra objetos distintos cada día.", 7 * 20));
	}
}
