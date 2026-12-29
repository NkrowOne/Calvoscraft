package gg.calvos.craft.juego;

import gg.calvos.craft.CalvosCraft;
import gg.calvos.craft.PaqueteRecursos;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FontDescription;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;

/**
 * El tamaño de lo que sale encima de la barra de objetos. Minecraft lo escribe todo igual de grande, así que cada tamaño es una
 * fuente propia (herramientas/generar_avisos.py). Todo lo que se manda ahí pasa por {@link #ajustar} y sale en pequeño;
 * lo urgente se escribe con {@link #alerta} y apenas mengua. Quien no tiene los gráficos del servidor lo ve como siempre.
 */
public final class Avisos {
	private static final FontDescription INFORMA = letra("aviso"), ALERTA = letra("alerta");

	private Avisos() {
	}

	private static FontDescription letra(String nombre) {
		return new FontDescription.Resource(Identifier.fromNamespaceAndPath(CalvosCraft.ID, nombre));
	}

	/** Lo que hay que leer a tiempo: cuentas atrás, combate y viajes cancelados. */
	public static MutableComponent alerta(String texto) {
		return Component.empty().withStyle(s -> s.withFont(ALERTA)).append(Texto.de(texto));
	}

	/** El tamaño de los avisos para lo que no va encima de la barra: la línea de arriba y el saludo al entrar. */
	static Component informa(ServerPlayer j, Component mensaje) {
		return PaqueteRecursos.tiene(j) ? Component.empty().withStyle(s -> s.withFont(INFORMA)).append(mensaje) : mensaje;
	}

	/** @param mensaje si ya trae su letra, la conserva */
	public static Component ajustar(ServerPlayer j, Component mensaje) {
		boolean suya = !FontDescription.DEFAULT.equals(mensaje.getStyle().getFont());
		if (!PaqueteRecursos.tiene(j)) {
			// Sin los gráficos, una fuente que no existe se vería como cuadros.
			return suya && ALERTA.equals(mensaje.getStyle().getFont()) ? mensaje.copy().withStyle(s -> s.withFont(FontDescription.DEFAULT)) : mensaje;
		}
		return suya ? mensaje : informa(j, mensaje);
	}
}
