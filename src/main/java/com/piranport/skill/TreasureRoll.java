package com.piranport.skill;

import java.util.function.Consumer;
import java.util.function.Predicate;
import java.util.function.Supplier;

public final class TreasureRoll {
    private TreasureRoll() {}

    public static <T> Consumer<T> once(Consumer<T> output, Supplier<T> roll, Predicate<T> empty) {
        return new Consumer<>() {
            private boolean rolled;

            @Override
            public void accept(T treasure) {
                if (!rolled && !empty.test(treasure)) {
                    rolled = true;
                    T replacement = roll.get();
                    if (!empty.test(replacement)) treasure = replacement;
                }
                output.accept(treasure);
            }
        };
    }
}
