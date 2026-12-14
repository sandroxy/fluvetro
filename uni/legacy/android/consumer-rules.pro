# The native plugin manifest and component prop annotations are read by the runtime.
-keepattributes RuntimeVisibleAnnotations
-keep public class com.sandrox.fluvetro.uni.** extends io.dcloud.feature.uniapp.ui.component.UniComponent {
    public <init>(...);
    @io.dcloud.feature.uniapp.ui.component.UniComponentProp <methods>;
}
