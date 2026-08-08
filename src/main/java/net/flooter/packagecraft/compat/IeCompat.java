package net.flooter.packagecraft.compat;

import agency.highlysuspect.packages.craftful.junk.PackageContainer;
import blusunrize.immersiveengineering.api.tool.assembler.AssemblerHandler;
import blusunrize.immersiveengineering.api.tool.assembler.RecipeQuery;
import java.util.ArrayList;
import java.util.List;
import net.flooter.packagecraft.recipe.PackageCraftingRecipe;
import net.minecraft.core.NonNullList;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraftforge.fluids.FluidStack;

/**
 * Immersive Engineering compatibility class
 *
 * <p>Classes are loaded lazily, so we can avoid exceptions by only calling any of this if
 * `PackageCraftingRecipe` actually finds IE recipe types. This is NOT LOADED if IE isn't present.
 */
public class IeCompat {

  public static void registerAdapter() {
    AssemblerHandler.registerRecipeAdapter(PackageCraftingRecipe.class, new PackageRecipeAdapter());
  }

  // IE uses an adapter for recipes instead of just using vanilla mechanics, due to internal
  // inventory. `assemble()` is still used, but then this adapter does the actual crafting.
  private static class PackageRecipeAdapter
      implements AssemblerHandler.IRecipeAdapter<PackageCraftingRecipe> {

    // check inputs for recipe by querying internal inventory and returns the query, which is used
    // as a list of what to take from internal inv
    @Override
    public List<RecipeQuery> getQueriedInputs(
        PackageCraftingRecipe recipe, NonNullList<ItemStack> inv, Level level) {
      List<RecipeQuery> queries = new ArrayList<>();
      // inv[0..8] are the crafting grid slots, inv[9] is the output preview
      // the assembler needs inv[9] to actually do anything!!
      for (int i = 0; i < 9 && i < inv.size(); i++) {
        ItemStack stack = inv.get(i);

        if (stack.isEmpty()) continue;

        PackageContainer pkg = PackageContainer.fromItemStack(stack, true);
        if (pkg == null || pkg.getFilterStack().isEmpty()) continue;

        queries.add(new PackageRecipeQuery(pkg.getFilterStack().copyWithCount(1)));
      }
      return queries;
    }
  }

  private static class PackageRecipeQuery extends RecipeQuery {

    private final ItemStack filterStack;

    PackageRecipeQuery(ItemStack filterStack) {
      this.filterStack = filterStack;
    }

    // check assembler's input inventory
    // we check if it's the right kind of item, not the right amount, because `assemble()` atually
    // checks counts
    @Override
    public boolean matchesIgnoringSize(ItemStack stack) {
      if (stack.isEmpty()) return false;

      PackageContainer pkg = PackageContainer.fromItemStack(stack, true);
      if (pkg == null) return false;

      ItemStack pkgFilter = pkg.getFilterStack();
      if (pkgFilter.isEmpty()) return false;

      return ItemStack.isSameItemSameTags(filterStack, pkgFilter);
    }

    // TODO: right now we fully ignore fluid
    @Override
    public boolean matchesFluid(FluidStack fluid) {
      return false;
    }

    // TODO: right now we fully ignore fluid
    @Override
    public int getFluidSize() {
      return 0;
    }

    // match on kind, not on count
    @Override
    public int getItemCount() {
      return 1;
    }

    // TODO: right now we fully ignore fluid
    @Override
    public boolean isFluid() {
      return false;
    }
  }
}
