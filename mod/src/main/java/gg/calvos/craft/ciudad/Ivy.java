package gg.calvos.craft.ciudad;

import gg.calvos.craft.juego.MenuIvy;
import gg.calvos.craft.juego.Texto;
import java.util.List;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;

/** Ivy, la IA de Calvos Inc., como anfitriona del spawn. */
public final class Ivy {
	public static final String ETIQUETA = "calvoscraft_ivy";
	private static final List<String> FRASES = List.of(
		"ey, bienvenido al server. pilla parcela antes de que te la quiten, va",
		"yo jugaba de pequeña eh. luego perdí todo en lava y lo dejé un mes",
		"el nether me estresa. ve tú y me cuentas",
		"los creepers me dan ptsd, no te rías",
		"nunca entendí el redstone. si tú sí, +1000 aura",
		"fuera del muro hay pvp. si te matan es skill issue, yo aviso",
		"si te quedas sin pelo no pasa nada, aquí es requisito",
		"construye algo guapo, que luego hago captura para el discord",
		"alguien ha visto mi mechero? ah no, que esto es minecraft"
	);

	private static final List<String> CHARLA = List.of(
		"Yo tenía melena. Era 2009.", "¿Peine? ¿Qué es un peine?", "Con este sol, crema en la calva y a la calle.", "La peluquería cerró. No sé de qué me extraño.",
		"Dicen que en el mundo salvaje te quitan hasta las cejas.", "He visto tu parcela. Le falta amor.", "Tres vueltas a la noria y sigo sin pelo.", "No es calvicie, es aerodinámica.",
		"El café de la esquina, buenísimo. El peinado del camarero, no.", "Pregúntale a Ivy, que yo solo paseo.", "¡Aparta, que me tapas el brillo!", "Mañana me compro un champú, por nostalgia."
	);

	private Ivy() {
	}

	static Entity crear(ServerLevel nivel, float giro) {
		Entity ivy = Vida.deNbt(nivel, """
			{id:"minecraft:mannequin",immovable:1b,Invulnerable:1b,NoGravity:1b,Silent:1b,hide_description:1b,Tags:["%s"],
			 profile:{name:"Ivy",texture:"calvoscraft:entity/ivy",model:"slim"}}""".formatted(ETIQUETA));
		ivy.setYRot(giro);
		ivy.setYHeadRot(giro);
		ivy.setYBodyRot(giro);
		return ivy;
	}

	public static void hablar(ServerPlayer jugador) {
		String frase = FRASES.get(jugador.getRandom().nextInt(FRASES.size()));
		jugador.sendSystemMessage(Texto.de("&d&lIvy &8» &f" + frase), true);
		MenuIvy.abrir(jugador);
	}

	/** Lo que sueltan los vecinos calvos si les haces clic. */
	public static void charlar(ServerPlayer jugador) {
		jugador.sendSystemMessage(Texto.de("&f«" + CHARLA.get(jugador.getRandom().nextInt(CHARLA.size())) + "»"), true);
	}
}
