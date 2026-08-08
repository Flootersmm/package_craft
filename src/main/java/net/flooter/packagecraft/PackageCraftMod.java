package net.flooter.packagecraft;

import net.flooter.packagecraft.compat.IeCompat;
import net.flooter.packagecraft.recipe.PackageCraftingRecipe;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.item.crafting.SimpleCraftingRecipeSerializer;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.event.lifecycle.FMLCommonSetupEvent;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

@Mod(PackageCraftMod.MOD_ID)
public class PackageCraftMod {
  public static final String MOD_ID = "packagecraft";

  // lazy reg of seralisers
  public static final DeferredRegister<RecipeSerializer<?>> RECIPE_SERIALIZERS =
      DeferredRegister.create(ForgeRegistries.RECIPE_SERIALIZERS, MOD_ID);

  // works with the recipe json to tell forge that we're registering package crafting stuff
  // even though the json doesn't have any recipes, and never will
  public static final RegistryObject<RecipeSerializer<PackageCraftingRecipe>> PACKAGE_CRAFTING =
      RECIPE_SERIALIZERS.register(
          "package_crafting",
          () -> new SimpleCraftingRecipeSerializer<>(PackageCraftingRecipe::new));

  public PackageCraftMod(FMLJavaModLoadingContext context) {
    IEventBus modBus = context.getModEventBus();
    RECIPE_SERIALIZERS.register(modBus);
    modBus.addListener(this::commonSetup);
  }

  // for iecompat, and cecompat on top of it as a bonus, we have to mess with ie adapters
  // see compat/IeCompat.java
  private void commonSetup(FMLCommonSetupEvent event) {
    if (ModList.get().isLoaded("immersiveengineering")) {
      IeCompat.registerAdapter();
    }
  }
}
