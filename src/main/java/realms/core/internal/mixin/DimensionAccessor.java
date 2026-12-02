package realms.core.internal.mixin;

import it.unimi.dsi.fastutil.ints.Int2ObjectMap;
import net.minecraft.core.world.Dimension;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(Dimension.class)
public interface DimensionAccessor {
	@Accessor("dimensionList")
	static Int2ObjectMap<Dimension> realmscore$getDimensionList() {
		throw new AssertionError();
	}
}
