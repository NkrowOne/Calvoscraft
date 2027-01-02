package gg.calvos.craft.juego;

import gg.calvos.craft.ciudad.Suceso;
import gg.calvos.craft.ciudad.Sucesos;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.minecraft.core.component.DataComponents;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.BowItem;
import net.minecraft.world.item.CrossbowItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/** Lo que llama la atención de un jugador: su arma, lo que estrena, sus juguetes y lo que gana. Aquí se decide qué cuenta; lo que hacen los vecinos, en {@link Sucesos}. */
public final class Curioseo {
	/** Cuántas veces lo apostado tiene que dar un premio para que sea mediano o grande. */
	private static final int MEDIANO = 3;
	static final int GRANDE = 10;
	/** De cada cuántas veces que pierde le da alguien ánimos: pasa a menudo y cansaría. */
	private static final int ANIMOS = 7;
	/** Lo que se recuerda de cada uno, en prendas y adornos. */
	private static final int RECUERDA = 200;
	private static final List<EquipmentSlot> ROPA = List.of(EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET);
	private static final Map<String, Suceso> JUGUETES = Map.ofEntries(
		Map.entry("avion", Suceso.VUELA), Map.entry("cometa_tiburon", Suceso.VUELA), Map.entry("platillo", Suceso.VUELA), Map.entry("dragon_papel", Suceso.VUELA),
		Map.entry("traca", Suceso.FUEGOS), Map.entry("bengala", Suceso.GRACIA), Map.entry("detonador", Suceso.PELIGRO), Map.entry("bola_disco", Suceso.BAILE), Map.entry("tiovivo", Suceso.BAILE),
		Map.entry("disfraz_dino", Suceso.SUSTO), Map.entry("confeti", Suceso.GRACIA), Map.entry("pompero", Suceso.POMPAS), Map.entry("matasuegras", Suceso.GRACIA), Map.entry("pollo_goma", Suceso.POLLO),
		Map.entry("lampara", Suceso.GRACIA), Map.entry("bola_cristal", Suceso.GRACIA), Map.entry("bola_nieve", Suceso.GRACIA), Map.entry("balon", Suceso.GRACIA), Map.entry("bocina", Suceso.RUIDO));
	/** Los que siguen llamando la atención mientras están fuera. */
	private static final Map<String, Suceso> SIGUEN = Map.of("cometa_tiburon", Suceso.VUELA, "platillo", Suceso.VUELA, "dragon_papel", Suceso.VUELA, "bola_disco", Suceso.BAILE, "tiovivo", Suceso.BAILE, "detonador", Suceso.FUEGOS);

	/** Lo que ya se le ha visto puesto desde que entró. */
	private static final Map<UUID, Set<Object>> VISTO = new HashMap<>();

	private Curioseo() {
	}

	static void salir(UUID id) {
		VISTO.remove(id);
	}

	static void tick(MinecraftServer s) {
		int t = s.getTickCount();
		if (t % 10 != 0) {
			return;
		}
		for (ServerPlayer j : s.getPlayerList().getPlayers()) {
			if (j.level().dimension() != Level.OVERWORLD || !Armas.lleva(j)) {
				continue;
			}
			ItemStack i = j.getMainHandItem();
			boolean tensa = i.getItem() instanceof BowItem && j.isUsingItem() || i.getItem() instanceof CrossbowItem && CrossbowItem.isCharged(i) || i.is(Items.TRIDENT) && j.isUsingItem();
			Sucesos.apuntar(j, tensa || arma(i), tensa);
			if (t % 20 == 0 && estrena(j)) {
				Sucesos.pasa(j, Suceso.ESTRENO);
			}
		}
	}

	private static boolean arma(ItemStack i) {
		return i.is(ItemTags.SWORDS) || i.is(ItemTags.SPEARS) || i.is(Items.MACE) || i.is(Items.TRIDENT) || i.getItem() instanceof BowItem || i.getItem() instanceof CrossbowItem || !i.isEmpty() && Armas.puesto(i) != null;
	}

	/** Si lleva puesto algo que no se le había visto. Lo que traía al entrar no cuenta. */
	private static boolean estrena(ServerPlayer j) {
		List<Object> lleva = new ArrayList<>();
		for (EquipmentSlot h : ROPA) {
			ItemStack i = j.getItemBySlot(h);
			if (!i.isEmpty()) {
				lleva.add(List.of(i.getItem(), String.valueOf(i.get(DataComponents.ITEM_MODEL)), String.valueOf(i.get(DataComponents.DYED_COLOR)), String.valueOf(i.get(DataComponents.TRIM))));
			}
		}
		Parcelas.Cuenta c = Parcelas.cuenta(j.getUUID());
		if (c.aura != null) {
			lleva.add("aura " + c.aura);
		}
		if (c.espalda != null) {
			lleva.add("espalda " + c.espalda);
		}
		if (!Mochila.puesta(j).isEmpty()) {
			lleva.add(Mochila.aspecto(Mochila.puesta(j)));
		}
		Set<Object> visto = VISTO.get(j.getUUID());
		if (visto == null || visto.size() > RECUERDA) {
			VISTO.put(j.getUUID(), new HashSet<>(lleva));
			return false;
		}
		return visto.addAll(lleva);
	}

	static void juguete(ServerPlayer j, String clave, Vec3 donde) {
		if (JUGUETES.containsKey(clave) && Armas.lleva(j)) {
			Sucesos.pasa(j, JUGUETES.get(clave), donde);
		}
	}

	/** Si lo que lleva en la mano no da miedo a nadie, aunque pegue con ello. */
	public static boolean deBroma(ServerPlayer j) {
		ItemStack i = j.getMainHandItem();
		return Feria.es(i) && Feria.de(i) != null && Feria.de(i).clave().equals("pollo_goma");
	}

	static void sigue(ServerPlayer j, String clave, Vec3 donde) {
		if (SIGUEN.containsKey(clave)) {
			Sucesos.pasa(j, SIGUEN.get(clave), donde);
		}
	}

	/** El final de una jugada del Casino: solo se celebran los premios medianos y grandes. */
	static void apuesta(ServerPlayer j, int apostado, int gana, boolean objeto) {
		if (gana >= apostado * GRANDE && gana > 0) {
			Sucesos.pasa(j, Suceso.GORDO);
		} else if (objeto || gana > 0 && gana >= apostado * MEDIANO) {
			Sucesos.pasa(j, Suceso.PREMIO);
		} else if (gana < apostado && j.getRandom().nextInt(ANIMOS) == 0) {
			Sucesos.pasa(j, Suceso.PIERDE);
		}
	}
}
