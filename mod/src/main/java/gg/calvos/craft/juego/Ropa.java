package gg.calvos.craft.juego;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.concurrent.CompletableFuture;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.DyedItemColor;

/**
 * De qué colores va un jugador, de la cabeza a los pies: los de su skin o, donde la lleve, los de su armadura.
 * Son para los cubos en que se deshace al viajar, para quien no los puede dibujar con su ropa de verdad (ciudad/CubosSencillos).
 */
public final class Ropa {
	/** Las alturas del cuerpo: dos de la cabeza, cuatro del torso y cuatro de las piernas. */
	public static final int ALTURAS = 10;
	/** Los de un teléfono, que no sabe teñir: un dibujo por color. Los lee generar_bedrock.py. */
	private static final String PALETA =
		"0a0b0f 1b130e 181322 2e1612 151f1b 1e1643 292014 1a2916 3f1934 272b47 452619 302d32 402d26 413014 3f267a 5f271c "
		+ "2d3c30 443928 204326 6a263b 5b341c 404419 593d34 632f6a 294852 4b2ba4 533e53 48474b 2f4682 763b1e 462bca 5c4a35 "
		+ "604924 8e2e2a 315579 4e1deb 92296d 832e91 9f2243 295e53 29612c 4c5a3d 7e483c 3951a8 575b58 7c5539 78584a 952db6 "
		+ "785c23 4256d6 7a6548 2a7b29 387386 c43a31 a25574 875ea7 357c58 a8594e 9c6342 687832 d32879 767077 876d62 ad32eb "
		+ "b15f2b e32a1e 447aa9 a16f5f d834a5 8f65d6 3c7bd5 96784e eb3958 d15972 94806c de32dd 858884 928c26 359e2e 6d972b "
		+ "419894 459e60 ca7d65 8b89da bc8932 e6782a bc8d5a d471d7 ae9274 e57863 d977ae b29184 4da3ba 8da57a cc9480 5eaae7 "
		+ "46b795 8fb05c 4bbf31 a8a8a9 41c167 e69967 e99988 cca872 b3b62b cda4d1 c7ae93 8cc42f 62c3e8 e1b230 ecb691 ecb970 "
		+ "44e140 eabbaf 5ad8dd 2be374 c7c8c7 8bd7bb 49e39f 4fe3c8 d3d570 47f01d 9ee581 9dea29 efd2a9 dee73a d5e8b6 eaeced";
	private static final int[] DE_PALETA = java.util.stream.Stream.of(PALETA.split(" ")).mapToInt(c -> Integer.parseInt(c, 16)).toArray();
	/** Las zonas de las que Bedrock lleva dos colores: la parte alta de la cabeza, la cara, el torso, los brazos, las piernas y los pies. */
	public static final int ZONAS = 6;
	private static final Map<String, Integer> ARMADURAS = Map.of("leather", 0xA06540, "chainmail", 0x8A8D92, "iron", 0xD8D8D8, "golden", 0xF2CF45, "diamond", 0x4AEDD9, "netherite", 0x4C484C, "copper", 0xD9805C, "turtle", 0x47BF4A);
	private static final int SIN_SKIN = 0x8FA3B8;

	private final List<List<Integer>> cuerpo = new ArrayList<>(), brazos = new ArrayList<>();

	private Ropa(ServerPlayer j, Fotomaton.Skin s) {
		for (int i = 0; i < ALTURAS; i++) {
			List<Integer> c = new ArrayList<>(), b = new ArrayList<>();
			if (i < 2) {
				puntos(s, c, 0, 8 + 4 * i, 32, 4, 32, 0);
			} else if (i < 6) {
				puntos(s, c, 16, 20 + 3 * (i - 2), 24, 3, 0, 16);
				puntos(s, b, 40, 20 + 3 * (i - 2), 14, 3, 0, 16);
				puntos(s, b, 32, 52 + 3 * (i - 2), 14, 3, 16, 0);
			} else {
				puntos(s, c, 0, 20 + 3 * (i - 6), 16, 3, 0, 16);
				puntos(s, c, 16, 52 + 3 * (i - 6), 16, 3, -16, 0);
			}
			EquipmentSlot donde = i < 2 ? EquipmentSlot.HEAD : i < 6 ? EquipmentSlot.CHEST : i < 9 ? EquipmentSlot.LEGS : EquipmentSlot.FEET;
			Integer metal = armadura(j.getItemBySlot(donde));
			if (metal != null) {
				c.replaceAll(x -> metal);
				b.replaceAll(x -> metal);
			}
			// Mezclados siempre igual, para que al llegar sean los mismos que al salir.
			Collections.shuffle(c, new Random(i));
			Collections.shuffle(b, new Random(i));
			this.cuerpo.add(c);
			this.brazos.add(b);
		}
	}

	/** Para tenerla a mano cuando haga falta: la skin se descarga aparte. */
	public static void preparar(ServerPlayer j) {
		Fotomaton.skin(j);
	}

	public static Ropa de(ServerPlayer j) {
		CompletableFuture<Fotomaton.Skin> s = Fotomaton.skin(j);
		return new Ropa(j, s.isDone() && !s.isCompletedExceptionally() ? s.join() : null);
	}

	/** Los de un trozo de la skin, con la capa de encima, que está esos puntos más allá. */
	private static void puntos(Fotomaton.Skin s, List<Integer> a, int x0, int y0, int ancho, int alto, int encimaX, int encimaY) {
		for (int y = y0; y < y0 + alto; y++) {
			for (int x = x0; x < x0 + ancho; x++) {
				int c = s == null ? 0xFF000000 | SIN_SKIN : s.en(x + encimaX, y + encimaY);
				if (c >>> 24 < 128) {
					c = s.en(x, y);
				}
				if (c >>> 24 >= 128) {
					a.add(c & 0xFFFFFF);
				}
			}
		}
		if (a.isEmpty()) {
			a.add(SIN_SKIN);
		}
	}

	private static Integer armadura(ItemStack i) {
		if (i.isEmpty()) {
			return null;
		}
		String material = BuiltInRegistries.ITEM.getKey(i.getItem()).getPath().replaceFirst("_.*", "");
		Integer c = ARMADURAS.get(material);
		return c == null ? null : material.equals("leather") ? Integer.valueOf(DyedItemColor.getOrDefault(i, c) & 0xFFFFFF) : c;
	}

	/** El color de un cubo de esa altura. @param brazo si es de un brazo; solo los hay a la altura del torso */
	public int color(int altura, int n, boolean brazo) {
		List<Integer> de = (brazo ? this.brazos : this.cuerpo).get(altura);
		return tono(de.get(n % de.size()), n);
	}

	/** Un poco más claro o más oscuro que el de al lado: la tela y el metal no son lisos. */
	private static int tono(int c, int n) {
		float k = 1 + 0.05F * (n % 3 - 1);
		int r = Math.min(255, Math.round((c >> 16 & 255) * k)), g = Math.min(255, Math.round((c >> 8 & 255) * k)), b = Math.min(255, Math.round((c & 255) * k));
		return 0xFF000000 | r << 16 | g << 8 | b;
	}

	/** Los dos colores que más se ven en esa zona, por su puesto en la paleta. */
	public int[] principales(int zona) {
		int[] veces = new int[DE_PALETA.length];
		int total = 0;
		for (int i = 0; i < ALTURAS; i++) {
			if (zona == (i < 2 ? i : i < 6 ? 2 : i < 9 ? 4 : 5) || zona == 3 && i >= 2 && i < 6) {
				for (int c : zona == 3 ? this.brazos.get(i) : this.cuerpo.get(i)) {
					veces[cercano(c)]++;
					total++;
				}
			}
		}
		int uno = 0, dos = -1;
		for (int i = 1; i < veces.length; i++) {
			uno = veces[i] > veces[uno] ? i : uno;
		}
		for (int i = 0; i < veces.length; i++) {
			// Parecido al primero no cuenta: se vería un solo color.
			if (i != uno && distancia(DE_PALETA[i], DE_PALETA[uno]) > 2500 && (dos < 0 || veces[i] > veces[dos])) {
				dos = i;
			}
		}
		return new int[] {uno, dos < 0 || veces[dos] * 10 < total ? uno : dos};
	}

	private static int cercano(int c) {
		int mejor = 0;
		for (int i = 1; i < DE_PALETA.length; i++) {
			mejor = distancia(DE_PALETA[i], c) < distancia(DE_PALETA[mejor], c) ? i : mejor;
		}
		return mejor;
	}

	/** Como la ve el ojo, más o menos: el verde pesa más. */
	private static int distancia(int a, int b) {
		int r = (a >> 16 & 255) - (b >> 16 & 255), g = (a >> 8 & 255) - (b >> 8 & 255), z = (a & 255) - (b & 255), m = (a >> 16 & 255) + (b >> 16 & 255);
		return ((1024 + m) * r * r >> 9) + 4 * g * g + ((1534 - m) * z * z >> 9);
	}
}
