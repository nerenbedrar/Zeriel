package es.narutsaka.tensura.entity;
import es.narutsaka.tensura.NarutsakaTensura;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.neoforged.neoforge.event.entity.EntityAttributeCreationEvent;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;
public class ModEntities {
    public static final DeferredRegister<EntityType<?>> ENTITIES =
        DeferredRegister.create(Registries.ENTITY_TYPE, NarutsakaTensura.MODID);
    /** Cucaracha Kuro: 3 bloques de alto (0.6 x 3.0). Sin spawn natural
     *  por ahora: sale con su huevo de aparicion / summon. */
    public static final DeferredHolder<EntityType<?>, EntityType<KuroCockroachEntity>> KURO_COCKROACH =
        ENTITIES.register("kuro_cockroach", () -> EntityType.Builder
            .of(KuroCockroachEntity::new, MobCategory.MONSTER)
            .sized(0.6f, 3.0f)
            .clientTrackingRange(10)
            .build("kuro_cockroach"));
    public static void registerAttributes(EntityAttributeCreationEvent event) {
        event.put(KURO_COCKROACH.get(), KuroCockroachEntity.createAttributes().build());
    }
}
