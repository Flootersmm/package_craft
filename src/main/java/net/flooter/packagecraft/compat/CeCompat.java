package net.flooter.packagecraft.compat;

import com.pression.compressedengineering.recipe.CERecipeTypes;
import java.util.Optional;
import net.minecraft.world.inventory.CraftingContainer;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.RecipeManager;
import net.minecraft.world.level.Level;

/**
 * Compressed Engineering compatibility class
 *
 * <p>Classes are loaded lazily, so we can avoid exceptions by only calling any of this if
 * `PackageCraftingRecipe` actually finds CE recipe types. This is NOT LOADED if CE isn't present.
 */
public class CeCompat {

  /**
   * Searches for a shaped or shapeless assembler recipe
   *
   * <p>Returns the first match. Shaped is tried, then shapeless (prevents overeager matches).
   */
  public static Optional<CraftingRecipe> findRecipe(
      RecipeManager manager, CraftingContainer container, Level level) {

    Optional<? extends CraftingRecipe> shaped =
        manager.getRecipeFor(CERecipeTypes.SHAPED_ASSEMBLY_RECIPE_TYPE.get(), container, level);

    // mapping produces an Optional, neat
    if (shaped.isPresent()) return shaped.map(r -> r);

    return manager
        .getRecipeFor(CERecipeTypes.SHAPELESS_ASSEMBLY_RECIPE_TYPE.get(), container, level)
        .map(r -> r);
  }
}
