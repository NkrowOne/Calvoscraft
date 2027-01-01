package gg.calvos.craft.red;

import gg.calvos.craft.juego.Formularios;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.function.IntConsumer;
import org.geysermc.cumulus.form.CustomForm;
import org.geysermc.cumulus.form.SimpleForm;
import org.geysermc.cumulus.util.FormImage;
import org.geysermc.geyser.api.GeyserApi;
import org.geysermc.geyser.api.connection.GeyserConnection;
import org.geysermc.geyser.text.MinecraftLocale;

/** Manda por Geyser los menús de {@link Formularios}. */
record FormulariosGeyser(GeyserApi geyser) implements Formularios.Emisor {
	@Override
	public boolean lista(UUID quien, String titulo, String texto, List<String[]> botones, IntConsumer alContestar) {
		GeyserConnection c = this.geyser.connectionByUuid(quien);
		if (c == null) {
			return false;
		}
		SimpleForm.Builder f = SimpleForm.builder().title(tal(titulo)).content(tal(texto));
		for (String[] b : botones) {
			if (b[1] == null) {
				f.button(tal(b[0]));
			} else {
				f.button(tal(b[0]), FormImage.Type.PATH, b[1]);
			}
		}
		// Con parámetro: a la otra forma, Geyser solo la llama al cerrar y no con una respuesta que no se entiende.
		f.closedOrInvalidResultHandler(r -> alContestar.accept(-1)).validResultHandler(r -> alContestar.accept(r.clickedButtonId()));
		return c.sendForm(f);
	}

	@Override
	public boolean casillas(UUID quien, String titulo, String texto, List<String> nombres, List<String> escritos, Consumer<List<String>> alContestar) {
		GeyserConnection c = this.geyser.connectionByUuid(quien);
		if (c == null) {
			return false;
		}
		CustomForm.Builder f = CustomForm.builder().title(tal(titulo));
		if (!texto.isEmpty()) {
			f.label(tal(texto));
		}
		for (int i = 0; i < nombres.size(); i++) {
			f.input(tal(nombres.get(i)), "Escribe aquí", tal(escritos.get(i)));
		}
		int primero = texto.isEmpty() ? 0 : 1;
		f.closedOrInvalidResultHandler(r -> alContestar.accept(null)).validResultHandler(r -> {
			List<String> escrito = new ArrayList<>();
			for (int i = 0; i < nombres.size(); i++) {
				String s = r.asInput(primero + i);
				escrito.add(s == null ? "" : s);
			}
			alContestar.accept(escrito);
		});
		return c.sendForm(f);
	}

	@Override
	public void cerrar(UUID quien) {
		GeyserConnection c = this.geyser.connectionByUuid(quien);
		if (c != null) {
			c.closeForm();
		}
	}

	/** Bedrock toma el signo «%» por el principio de un dato que hay que rellenar. */
	private static String tal(String texto) {
		return texto.replace("%", "%%");
	}

	@Override
	public String traducir(UUID quien, String clave) {
		GeyserConnection c = this.geyser.connectionByUuid(quien);
		return c == null ? null : MinecraftLocale.getLocaleStringIfPresent(clave, c.locale());
	}
}
