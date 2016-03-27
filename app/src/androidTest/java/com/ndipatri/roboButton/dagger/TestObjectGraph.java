package com.ndipatri.iot.roboButton.dagger;

import android.content.Context;

import com.ndipatri.iot.roboButton.activities.MainActivityIntegrationTest;

import javax.inject.Singleton;

import dagger.Component;

/**
 * This provides a Graph for us to use within the androidTest package scope.
 */
@Singleton
@Component(modules = {RBModule.class})
public interface TestObjectGraph extends ObjectGraph {

    void inject(MainActivityIntegrationTest thingy);

    final class Initializer {
        public static TestObjectGraph init(Context context) {
            return DaggerTestObjectGraph.builder().rBModule(new RBModule(context)).build();
        }
    }
}

