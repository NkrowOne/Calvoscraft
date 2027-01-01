package gg.calvos.craft.mixin;

import gg.calvos.craft.cliente.Progresos;
import java.util.Collection;
import java.util.Map;
import net.minecraft.advancements.AdvancementHolder;
import net.minecraft.client.gui.screens.advancements.AdvancementTab;
import net.minecraft.client.gui.screens.advancements.AdvancementWidget;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.ModifyConstant;

/** El mapa de una categoría mide lo que diga cliente/Progresos.java, y empieza por donde más hay que ver. */
@Mixin(AdvancementTab.class)
abstract class AdvancementTabMixin implements Progresos.Categoria {
	@Shadow
	@Final
	private Map<AdvancementHolder, AdvancementWidget> widgets;
	@Shadow
	@Final
	private AdvancementWidget root;
	@Shadow
	@Final
	private ItemStack icon;
	@Shadow
	@Final
	private Identifier background;
	@Shadow
	private double scrollX;
	@Shadow
	private double scrollY;
	@Shadow
	private int minX;
	@Shadow
	private int minY;
	@Shadow
	private int maxX;
	@Shadow
	private int maxY;
	@Shadow
	private boolean centered;

	@Shadow
	public abstract boolean canScrollHorizontally();

	@Shadow
	public abstract boolean canScrollVertically();

	@ModifyConstant(method = {"tick", "scroll", "canScrollHorizontally"}, constant = @Constant(intValue = 234))
	private int calvoscraft$ancho(int suyo) {
		return Progresos.anchoDelMapa(suyo);
	}

	@ModifyConstant(method = {"tick", "scroll", "canScrollVertically"}, constant = @Constant(intValue = 113))
	private int calvoscraft$alto(int suyo) {
		return Progresos.altoDelMapa(suyo);
	}

	@Override
	public Collection<AdvancementWidget> calvoscraft$logros() {
		return this.widgets.values();
	}

	@Override
	public ItemStack calvoscraft$icono() {
		return this.icon;
	}

	@Override
	public Identifier calvoscraft$fondo() {
		return this.background;
	}

	@Override
	public int[] calvoscraft$sitio() {
		if (!this.centered) {
			int w = Progresos.anchoDelMapa(0), h = Progresos.altoDelMapa(0);
			this.scrollX = this.canScrollHorizontally() ? 0 : (w - this.maxX - this.minX) / 2;
			this.scrollY = this.canScrollVertically() ? Progresos.empieza(this.widgets.values(), this.root, this.maxY) : (h - this.maxY - this.minY) / 2;
			this.centered = true;
		}
		return new int[]{Mth.floor(this.scrollX), Mth.floor(this.scrollY)};
	}

	@Override
	public void calvoscraft$recolocar() {
		this.centered = false;
	}
}
