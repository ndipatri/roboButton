package com.ndipatri.iot.roboButton.dagger;

import android.app.Activity;
import android.support.test.InstrumentationRegistry;
import android.test.ActivityInstrumentationTestCase2;

import com.ndipatri.iot.roboButton.RBApplication;

public class InjectableActivityInstrumentationTest<T extends Activity> extends ActivityInstrumentationTestCase2<T> {

    protected RBApplication targetApplication;

    public InjectableActivityInstrumentationTest(Class<T> activityClass) {
        super(activityClass);
    }

    @Override
    protected void setUp() throws Exception {
        super.setUp();

        targetApplication = (RBApplication)getInstrumentation().getTargetContext().getApplicationContext();

        injectInstrumentation(InstrumentationRegistry.getInstrumentation());

        // By creating the graph here BEFORE it's used by the activity, we can inject our mock collaborator.
        TestObjectGraph testObjectGraph = TestObjectGraph.Initializer.init(targetApplication);
        targetApplication.setGraph(testObjectGraph);
    }
}
