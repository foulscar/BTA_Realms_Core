package realms.core.internal.mixin;

import net.minecraft.core.block.Blocks;
import net.minecraft.core.block.Block;
import net.minecraft.core.world.Dimension;
import org.objectweb.asm.Opcodes;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

@Mixin(net.minecraft.core.world.PortalHandler.class)
public abstract class PortalHandlerMixin {
	@Redirect(
		method = "generatePortal",
		at = @At(
			value = "FIELD",
			target = "Lnet/minecraft/core/world/Dimension;portalBlock:Lnet/minecraft/core/block/Block;",
			opcode = Opcodes.GETFIELD
		),
		require = 4
	)
	private static Block<?> realmscore$portalBlockOrNether(Dimension dimension) {
		return dimension.portalBlock != null ? dimension.portalBlock : Blocks.PORTAL_NETHER;
	}

	@Redirect(
		method = "attemptToTeleportToClosestPortal",
		at = @At(
			value = "FIELD",
			target = "Lnet/minecraft/core/world/Dimension;portalBlock:Lnet/minecraft/core/block/Block;",
			opcode = Opcodes.GETFIELD
		),
		require = 2
	)
	private static Block<?> realmscore$searchPortalBlockOrNether(Dimension dimension) {
		return realmscore$portalBlockOrNether(dimension);
	}
}
