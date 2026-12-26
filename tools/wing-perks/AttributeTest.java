package com.pedrodalben.bigbangessentials.economy.gems.wings;

import java.util.*;
import net.minecraft.core.Holder;
import net.minecraft.world.entity.ai.attributes.*;
import static com.pedrodalben.bigbangessentials.economy.gems.wings.WingBenefits.*;

class AttributeTest {
    public static void main(String[] args) {
        if (!AttributeTest.class.desiredAssertionStatus()) throw new AssertionError("Use -ea");
        var console = System.out;
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
        for (var effect : List.of(Effect.WALK_SPEED, Effect.MINING_SPEED)) {
            var value = new AttributeInstance(Holder.direct(new RangedAttribute("test",1,0,10)), a -> {});
            var bonus = Optional.of(new Decision(new Rule(effect,5,0),new Cursor(UUID.randomUUID(),1,0),
                    OptionalDouble.empty()));
            WingServerEffects.apply(value,bonus,effect);
            WingServerEffects.apply(value,bonus,effect);
            assert value.getValue() == 1.05 && value.getModifiers().size()==1;
            WingServerEffects.apply(value,Optional.empty(),effect);
            assert value.getValue() == 1 && value.getModifiers().isEmpty();
        }
        console.println("AttributeTest OK: walk + mining, no stack, clear");
    }
}
