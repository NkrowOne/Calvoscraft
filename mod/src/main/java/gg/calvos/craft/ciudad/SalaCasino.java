package gg.calvos.craft.ciudad;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.mojang.math.Transformation;
import gg.calvos.craft.juego.Ganadores;
import gg.calvos.craft.juego.Texto;
import gg.calvos.craft.juego.VentanaDibujada;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Brightness;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/**
 * Lo que adorna el Casino (herramientas/esculpir_casino.py) y las pantallas de la entrada, con los mejores premios, los últimos y quién los ganó. Los sitios, en herramientas/ciudad/casino.py.
 * Son piezas quietas. Las letras solo se cambian cuando alguien gana un premio grande.
 */
public final class SalaCasino {
	private static final Brightness LUZ = new Brightness(12, 15);
	/** Las medidas de la pantalla, en puntos del modelo: las de esculpir_casino.py. */
	private static final float MEDIA = 13, ARRIBA = 36.2F, FILA = 6.6F, FONDO = 1.35F;
	/** Cada premio ocupa cuatro renglones de texto, el último en blanco, y la cara, uno de letra cuatro veces mayor. */
	private static final int RENGLON = 10, RENGLONES = 4, CARA = 8;
	private static final float LETRA = FILA / (RENGLONES * RENGLON);
	/** El centro de cada casilla de la vitrina, como la ve quien la mira: arriba, a la izquierda y a la derecha; abajo, igual. En puntos del modelo. */
	private static final float[][] CASILLAS = {{-9.6F, 28.2F}, {9.6F, 28.2F}, {-9.6F, 12.4F}, {9.6F, 12.4F}};
	private static final int ANCHO = 112;
	/** Dónde empiezan las caras y las letras. */
	private static final float CARAS = -MEDIA + 0.7F, LETRAS = CARAS + CARA * RENGLONES * LETRA + 0.9F;
	private static final int CENTRADO = Math.round(2 * (LETRAS / LETRA + ANCHO / 2F));

	private static final List<Pantalla> PANTALLAS = new ArrayList<>();
	private static int version = -1;

	private SalaCasino() {
	}

	static void preparar(ServerLevel nivel) {
		PANTALLAS.clear();
		version = -1;
		JsonObject casino = Boceto.DATOS.getAsJsonObject("casino");
		for (JsonElement e : casino.getAsJsonArray("adornos")) {
			adorno(nivel, e.getAsJsonObject());
		}
		for (JsonElement e : casino.getAsJsonArray("pantallas")) {
			PANTALLAS.add(new Pantalla(nivel, e.getAsJsonObject()));
		}
		expositor(nivel, casino.getAsJsonObject("premios"));
	}

	private static float n(JsonObject o, String clave) {
		return o.get(clave).getAsFloat();
	}

	static Quaternionf frente(float giro) {
		return new Quaternionf().rotateY((float) Math.toRadians(-giro));
	}

	private static void adorno(ServerLevel nivel, JsonObject o) {
		String modelo = "casino/" + o.get("modelo").getAsString();
		double x = o.get("x").getAsDouble(), y = o.get("y").getAsDouble(), z = o.get("z").getAsDouble();
		float giro = n(o, "giro"), escala = n(o, "escala"), medio = 1.5F * escala;
		Vida.poner(x, y, z, () -> new FigurasBedrock.Ancla(nivel, "obra").con("cual", FigurasBedrock.obra(modelo)).con("giro", giro));
		Vida.poner(x, y - medio, z, () -> {
			Adorno.Figura f = new Adorno.Figura(nivel, modelo, Adorno::conGraficos);
			f.setTransformation(Adorno.forma(0, medio, 0, frente(giro), escala));
			f.setBrightnessOverride(LUZ);
			f.setViewRange(n(o, "lejos"));
			f.setWidth(2 * medio * 1.42F);
			f.setHeight(2 * medio);
			return f;
		});
	}

	/** Los objetos de la vitrina de la Megaloot. Son los del juego: se ven igual con el modpack y sin él. */
	private static void expositor(ServerLevel nivel, JsonObject o) {
		float punto = n(o, "escala") / 16, giro = n(o, "giro");
		JsonArray objetos = o.getAsJsonArray("objetos");
		for (int i = 0; i < CASILLAS.length; i++) {
			ItemStack objeto = new ItemStack(BuiltInRegistries.ITEM.getValue(Identifier.withDefaultNamespace(objetos.get(i).getAsString())));
			boolean bloque = objeto.getItem() instanceof BlockItem;
			Vector3f d = frente(giro).transform(new Vector3f(CASILLAS[i][0], CASILLAS[i][1] + 0.7F, 1.2F).mul(punto));
			double x = o.get("x").getAsDouble() + d.x, y = o.get("y").getAsDouble() + d.y, z = o.get("z").getAsDouble() + d.z;
			Vida.poner(x, y, z, () -> {
				Adorno.Figura f = new Adorno.Figura(nivel, "obra", j -> !Adorno.esBedrock(j));
				f.setItemStack(objeto);
				f.setTransformation(Adorno.forma(0, 0, 0, bloque ? frente(giro).rotateX(0.35F).rotateY(0.6F) : frente(giro).rotateY((float) Math.PI), (bloque ? 6.4F : 9.6F) * punto));
				f.setBrightnessOverride(LUZ);
				f.setViewRange(0.5F);
				return f;
			});
			Vida.poner(x, y - 0.3, z, () -> new Suelto(nivel, objeto));
		}
	}

	/** Un objeto suelto, que Bedrock ya sabe dibujar. No es de verdad: no se puede recoger, ni cae, ni desaparece. */
	private static final class Suelto extends ItemEntity {
		private Suelto(ServerLevel nivel, ItemStack objeto) {
			super(EntityTypes.ITEM, nivel);
			this.setItem(objeto.copy());
			this.setNoGravity(true);
			this.setNeverPickUp();
		}

		@Override
		public void tick() {
		}

		@Override
		public void playerTouch(Player j) {
		}

		@Override
		public boolean broadcastToPlayer(ServerPlayer j) {
			return Adorno.esBedrock(j) && super.broadcastToPlayer(j);
		}

		@Override
		public boolean shouldBeSaved() {
			return false;
		}
	}

	/** Una vez por segundo: si hay un premio nuevo, cambia las letras. */
	public static void tick(int ahora) {
		if (ahora % 20 == 0 && version != Ganadores.version()) {
			version = Ganadores.version();
			PANTALLAS.forEach(Pantalla::cambiar);
		}
	}

	// --- Las pantallas ----------------------------------------------------------------------------------------

	/** Una columna de caras y otra de letras, sobre el marco esculpido. Quien no tiene los gráficos ve una lista con su título. */
	private static final class Pantalla {
		private final boolean mejores;
		private final Vida.Pieza caras, letras, sencilla;

		private Pantalla(ServerLevel nivel, JsonObject o) {
			this.mejores = o.get("cual").getAsString().equals("mejores");
			float punto = n(o, "escala") / 16, giro = n(o, "giro"), letra = LETRA * punto / 0.025F, cara = RENGLONES * LETRA;
			Vec3 base = new Vec3(o.get("x").getAsDouble(), o.get("y").getAsDouble(), o.get("z").getAsDouble());
			// El texto cuelga de su último renglón, y el juego lo corre un punto a la derecha.
			this.caras = this.columna(nivel, base, giro, punto, CARAS + CARA * cara / 2 - cara, ARRIBA - RENGLONES * LETRA - (Ganadores.CABEN * RENGLON - 1) * cara, letra * RENGLONES, false);
			this.letras = this.columna(nivel, base, giro, punto, LETRAS + (ANCHO / 2F - 1) * LETRA, ARRIBA - 5.5F * LETRA - ((Ganadores.CABEN * RENGLONES - 1) * RENGLON - 1) * LETRA, letra, true);
			Vector3f d = frente(giro).transform(new Vector3f(0, 14 * punto, 3 * punto));
			this.sencilla = Vida.poner(base.x + d.x, base.y + d.y, base.z + d.z, () -> {
				Adorno.Letrero l = new Adorno.Letrero(nivel, this.lista(), 1000, 0xE0200C12, j -> !Adorno.conGraficos(j));
				l.setBillboardConstraints(Display.BillboardConstraints.FIXED);
				l.setYRot(giro);
				l.setTransformation(new Transformation(null, null, new Vector3f(1.4F), null));
				l.setViewRange(0.6F);
				return l;
			});
		}

		/** @param lado del centro a la derecha de quien mira @param alto donde acaba el último renglón: los dos, en puntos del modelo */
		private Vida.Pieza columna(ServerLevel nivel, Vec3 base, float giro, float punto, float lado, float alto, float tamano, boolean letras) {
			Vector3f d = frente(giro).transform(new Vector3f(lado * punto, alto * punto, FONDO * punto));
			return Vida.poner(base.x + d.x, base.y + d.y, base.z + d.z, () -> {
				Adorno.Letrero l = new Adorno.Letrero(nivel, letras ? this.letras() : this.caras(), 1000, 0, Adorno::conGraficos);
				l.setBillboardConstraints(Display.BillboardConstraints.FIXED);
				l.setYRot(giro);
				if (letras) {
					this.alinear(l);
				}
				l.setTransformation(new Transformation(null, null, new Vector3f(tamano), null));
				// De más lejos no se leen: no hace falta dibujarlas.
				l.setViewRange(0.8F);
				l.setWidth(6);
				l.setHeight(7);
				return l;
			});
		}

		private List<Ganadores.Ganado> premios() {
			return this.mejores ? Ganadores.mejores() : Ganadores.ultimos();
		}

		/** Las letras de los premios empiezan junto a las caras. El aviso de que aún no hay ganadores va centrado. */
		private void alinear(Adorno.Letrero l) {
			l.setFlags((byte) (Display.TextDisplay.FLAG_SHADOW | (this.avisa() ? 0 : Display.TextDisplay.FLAG_ALIGN_LEFT)));
		}

		/** En la de los mejores, los puestos libres enseñan premios por ganar; la de los últimos, mientras esté vacía, lo dice. */
		private boolean avisa() {
			return !this.mejores && this.premios().isEmpty();
		}

		private void cambiar() {
			if (this.letras.viva()) {
				this.alinear((Adorno.Letrero) this.letras.entidad);
			}
			poner(this.caras, this.caras());
			poner(this.letras, this.letras());
			poner(this.sencilla, this.lista());
		}

		private static void poner(Vida.Pieza p, Component texto) {
			if (p.viva()) {
				((Adorno.Letrero) p.entidad).setText(texto);
			}
		}

		private Component caras() {
			List<Ganadores.Ganado> l = this.premios();
			MutableComponent t = Component.empty();
			for (int i = 0; i < Ganadores.CABEN; i++) {
				t.append(i == 0 ? "" : "\n").append(i < l.size() ? l.get(i).cara() : this.mejores ? Ganadores.POR_GANAR.get(i - l.size()).icono() : Component.literal(" "));
			}
			return t;
		}

		private Component letras() {
			List<Ganadores.Ganado> l = this.premios();
			// El primer renglón en blanco mide siempre lo mismo: así las letras no se mueven de su sitio con cada nombre.
			Component ancho = VentanaDibujada.espacio(ANCHO);
			if (this.avisa()) {
				// La columna no está en medio de la pantalla: el espacio del final lleva cada renglón a su centro.
				MutableComponent t = Component.empty().append(ancho).append("\n".repeat(4));
				String[] dice = {"Todavía no hay", "ganadores", "", "", "", "", "", "", "El primero", "puedes ser tú"};
				for (int i = 0; i < dice.length; i++) {
					t.append(Component.literal(dice[i]).withColor(i < 2 ? 0xFFFFFF : 0xFFD65C)).append(VentanaDibujada.espacio(CENTRADO)).append("\n");
				}
				return t.append("\n".repeat(4)).append(" ");
			}
			MutableComponent t = Component.empty();
			for (int i = 0; i < Ganadores.CABEN; i++) {
				if (i > 0) {
					t.append("\n").append(i == 1 ? ancho : Component.empty()).append("\n");
				}
				if (i < l.size()) {
					Ganadores.Ganado g = l.get(i);
					t.append(Texto.de("&f")).append(Component.literal(g.nombre()).withColor(0xFFFFFF)).append("\n").append(Component.literal(g.juego()).withColor(0xC9A3A0)).append("\n").append(Texto.de("&e" + g.corto(ANCHO)));
				} else if (this.mejores) {
					Ganadores.PorGanar g = Ganadores.POR_GANAR.get(i - l.size());
					t.append(Component.literal(g.juego()).withColor(0xC9A3A0)).append("\n").append(Component.literal("Por ganar").withColor(0x8E6F70)).append("\n").append(Texto.de("&e" + g.premio()));
				} else {
					t.append("\n\n");
				}
			}
			return t;
		}

		private Component lista() {
			MutableComponent t = Texto.de(this.mejores ? "&6&lMejores premios" : "&6&lÚltimos premios");
			List<Ganadores.Ganado> l = this.premios();
			if (l.isEmpty()) {
				return t.append(Texto.de(this.mejores ? "\n&fEl primer gran premio aparecerá aquí" : "\n&fTodavía no hay ganadores"));
			}
			for (Ganadores.Ganado g : l) {
				t.append("\n").append(Component.literal(g.nombre()).withColor(0xFFFFFF)).append(Texto.de("&7, " + g.juego() + ": &e" + g.premio()));
			}
			return t;
		}
	}
}
