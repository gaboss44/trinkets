package dev.emi.trinkets.mixin;

import com.llamalad7.mixinextras.injector.v2.WrapWithCondition;
import com.mojang.blaze3d.systems.RenderSystem;
import dev.emi.trinkets.CreativeTrinketScreen;
import dev.emi.trinkets.TrinketScreen;
import dev.emi.trinkets.TrinketScreenManager;
import dev.emi.trinkets.TrinketSlot;
import dev.emi.trinkets.TrinketsClient;
import dev.emi.trinkets.mixin.accessor.CreativeSlotAccessor;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.screen.ingame.CreativeInventoryScreen.CreativeSlot;
import net.minecraft.client.gui.screen.ingame.HandledScreen;
import net.minecraft.screen.ScreenHandler;
import net.minecraft.screen.slot.Slot;
import net.minecraft.util.Identifier;
import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Keeps the Trinkets slot depth ordering and renders deferred slots in the
 * classic 1.21.1 HandledScreen render pass. Minecraft 1.21.1 draws slots
 * directly from render(); it does not have the later drawSlots method.
 */
@Mixin(HandledScreen.class)
public abstract class HandledScreenMixin extends Screen {
	@Shadow @Nullable protected Slot focusedSlot;
	@Shadow @Final protected ScreenHandler handler;
	@Shadow protected abstract void drawSlot(DrawContext context, Slot slot);

	@Unique
	private static final Identifier MORE_SLOTS = Identifier.of("trinkets", "textures/gui/more_slots.png");
	@Unique
	private static final Identifier BLANK_BACK = Identifier.of("trinkets", "textures/gui/blank_back.png");
	@Unique
	private static final Identifier SLOT_HIGHLIGHT_BACK_TEXTURE = Identifier.ofVanilla("container/slot_highlight_back");

	private HandledScreenMixin() {
		super(null);
	}

	@Inject(at = @At("HEAD"), method = "removed")
	private void removed(CallbackInfo info) {
		if ((Object) this instanceof TrinketScreen) {
			TrinketScreenManager.removeSelections();
			TrinketScreenManager.close();
		}
	}

	@WrapWithCondition(
		at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/screen/ingame/HandledScreen;drawSlot(Lnet/minecraft/client/gui/DrawContext;Lnet/minecraft/screen/slot/Slot;)V"),
		method = "render"
	)
	private boolean trinkets$skipDeferredSlots(HandledScreen<?> screen, DrawContext context, Slot slot) {
		return !(slot instanceof TrinketSlot trinketSlot) || !trinketSlot.renderAfterRegularSlots();
	}

	@Inject(
		method = "render",
		at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/screen/ingame/HandledScreen;drawForeground(Lnet/minecraft/client/gui/DrawContext;II)V")
	)
	private void trinkets$drawDeferredSlots(DrawContext context, int mouseX, int mouseY, float delta, CallbackInfo info) {
		// HandledScreen.render has already translated the matrix by (x, y).
		if ((Object) this instanceof CreativeTrinketScreen creativeScreen) {
			creativeScreen.trinkets$renderCreative(context, mouseX, mouseY, delta);
			return;
		}

		if ((Object) this instanceof TrinketScreen) {
			for (Slot slot : this.handler.slots) {
				if (slot instanceof TrinketSlot trinketSlot && trinketSlot.renderAfterRegularSlots() && slot.isEnabled()) {
					this.drawSlot(context, slot);
				}
			}
		}
	}

	@Inject(at = @At(value = "INVOKE", target = "Lnet/minecraft/client/util/math/MatrixStack;translate(FFF)V"), method = "drawSlot")
	private void changeZ(DrawContext context, Slot slot, CallbackInfo info) {
		if (slot instanceof TrinketSlot trinketSlot) {
			Identifier texture = trinketSlot.getBackgroundIdentifier();
			if (!slot.getStack().isEmpty() || texture == null) {
				texture = BLANK_BACK;
			}
			RenderSystem.enableDepthTest();
			if (trinketSlot.isTrinketFocused()) {
				context.drawTexture(texture, slot.x, slot.y, 310, 0, 0, 16, 16, 16, 16);
				if (slot == this.focusedSlot && slot.canBeHighlighted()) {
					context.drawGuiTexture(SLOT_HIGHLIGHT_BACK_TEXTURE, slot.x - 4, slot.y - 4, 24, 24);
				}
				context.getMatrices().translate(0, 0, 70);
			} else {
				context.drawTexture(texture, slot.x, slot.y, 0, 0, 0, 16, 16, 16, 16);
				context.drawTexture(MORE_SLOTS, slot.x - 1, slot.y - 1, 0, 4, 4, 18, 18, 256, 256);
			}
		}
		if (TrinketsClient.activeGroup != null && TrinketsClient.activeGroup.getSlotId() == slot.id) {
			context.getMatrices().translate(0, 0, 70);
		}
	}

	@Inject(at = @At("HEAD"), method = "isPointOverSlot", cancellable = true)
	private void isPointOverSlot(Slot slot, double pointX, double pointY, CallbackInfoReturnable<Boolean> info) {
		if (TrinketsClient.activeGroup != null) {
			if (slot instanceof TrinketSlot trinketSlot) {
				if (!trinketSlot.isTrinketFocused()) {
					info.setReturnValue(false);
				}
			} else {
				if (slot instanceof CreativeSlot creativeSlot) {
					if (((CreativeSlotAccessor) creativeSlot).getSlot().id != TrinketsClient.activeGroup.getSlotId()) {
						info.setReturnValue(false);
					}
				} else if (slot.id != TrinketsClient.activeGroup.getSlotId()) {
					info.setReturnValue(false);
				}
			}
		}
	}
}
