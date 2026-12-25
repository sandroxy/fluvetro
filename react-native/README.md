# Fluvetro for React Native

Place a glass button over a scrolling list, put your own content on a translucent card, or let people drag a lens across a row of tabs. The lens enlarges and refracts the parts of each icon and title beneath it. Your app decides when to navigate.

Android renders a view you explicitly designate as the backdrop. iOS uses UIKit materials and the content behind the control. Press feedback, dragging and spring motion run in native code. A drag previews a choice without sending a stream of JS updates.

## Install

```sh
npm install @sandrox/fluvetro
```

These examples target React Native 0.81 and React 19. Both Fabric and Paper use the same JS API. Use a native build with autolinking enabled.

| Target | Setup |
| --- | --- |
| Android | Set `minSdk` to at least 24. Use the React Native Gradle plugin and include `mavenCentral()` in your dependency repositories. Gradle resolves both Fluvetro libraries. |
| iOS | Use Xcode 26 or later and target iOS 15.1 or later. Run `pod install` in the app's `ios` directory and build the workspace. The npm package includes the native Swift code. Linking a separate Fluvetro package or XCFramework can introduce duplicate symbols. |

Rebuild the app after installation or upgrades. After switching architectures, reinstall Pods and rebuild. If you install the tarball from [GitHub Releases](https://github.com/sandroxy/fluvetro/releases), check its SHA-256 against the matching sidecar first. For a local build, open `DEVELOPMENT.md` in your checkout and follow “Framework consumers” to build the matching Android dependencies.

## Add a selector

Render `Filter` in a screen with room for the control and its shadow. The stripe makes it easy to see how the background bends. The sample starts with a light theme. Pass your actual screen appearance and colors in production.

```tsx
import React, {useState} from 'react';
import {View} from 'react-native';
import {GlassBackdrop, GlassView, type GlassEvent} from '@sandrox/fluvetro';

const colors = {
  source: 'filters', dark: false, baseColor: '#FFFFFF',
  fallbackColor: '#E8EDF3', color: '#102040', selectedColor: '#005BCD',
};

export function Filter({active = true}: {active?: boolean}) {
  const [selected, select] = useState(0);
  const [height, resize] = useState(56);

  function handle(event: GlassEvent) {
    if (event.kind === 'change') select(event.index);
    if (event.kind === 'layout') resize(Math.max(56, event.height));
    if (event.kind === 'error') console.error(event.status, event.message);
  }

  return (
    <View style={{height: height + 80}}>
      <GlassBackdrop name="filters" style={{flex: 1, backgroundColor: '#83A9D3'}}>
        <View style={{marginLeft: 80, width: 48, flex: 1, backgroundColor: '#D05F69'}} />
      </GlassBackdrop>
      <GlassView
        style={{position: 'absolute', left: 24, right: 24, top: 40, height}}
        options={{...colors, active, items: ['All', 'Warm', 'Cool'], selected}}
        onGlassEvent={handle}
      />
    </View>
  );
}
```

On Android, put the background in `GlassBackdrop` and the glass above it as a **sibling**. Give the backdrop a unique name within the window. Several controls can use that name. On iOS, `GlassBackdrop` acts as a layout container. Both platforms validate the same options.

Press the selected item and drag across a boundary. The native control changes its selection on release. Save `event.index` on `change` and include it in the next render. To keep a hidden screen mounted, pass `active={false}` to `Filter` and restore it on return.

### Choose what happens on release

Set `dragReleasePolicy` alongside `items` and `selected`. The finger can reach the next item before the lens does, especially when a drag starts near an edge.

| Value | Result |
| --- | --- |
| `'preview'` (default) | Select the previewed item, even on release outside the bar. |
| `'inside'` | Select the previewed item inside the original bounds, including the 4 dp / 4 pt inset. Release outside to cancel. |
| `'hitItem'` | Select the enabled item under the finger. Release in the inset, outside the bar or over a disabled item to cancel. |

You can drag out and back before releasing. Cancellation leaves the selection unchanged. Set `allowVerticalScroll: true` inside a vertically scrolling parent. Taps and accessibility actions keep their native behavior.

## Add a button or a custom card

The following component reuses `colors` and the imports above. To try it, give the sample screen a height of 240 and replace its selector with `<Actions open={() => console.log('Open')} active={active} />`. Use the native label for a single action or `GlassSurface` for arbitrary React children.

```tsx
import {Pressable, Text} from 'react-native';
import {GlassSurface} from '@sandrox/fluvetro';

export function Actions({open, active}: {open: () => void; active: boolean}) {
  function handle(event: GlassEvent) {
    if (event.kind === 'press') open();
    if (event.kind === 'error') console.error(event.status, event.message);
  }

  return (
    <View style={{position: 'absolute', top: 24, left: 24, right: 24, gap: 16}}>
      <GlassView style={{width: 144, height: 56}}
        options={{...colors, active, label: 'Open'}} onGlassEvent={handle} />
      <GlassSurface style={{padding: 20, minHeight: 88}}
        options={{...colors, active, radius: 18}} onGlassEvent={handle}>
        <Pressable accessibilityRole="button" disabled={!active} onPress={open}>
          <Text>Open saved items</Text>
        </Pressable>
      </GlassSurface>
    </View>
  );
}
```

Keep the backdrop tall enough to cover both controls. These fixed button dimensions suit the sample text. Respond to `layout` for longer labels and large fonts. Children of `GlassSurface` keep their own layout, focus and touch handlers. Disable those handlers yourself when necessary.

## Options

Send a complete `GlassOptions` object on each update. Use `#RRGGBB` or `#AARRGGBB` colors, with the alpha byte first. All six fields in `colors` above are required.

| Field | Meaning |
| --- | --- |
| `source` | Backdrop name, 1–128 ASCII letters, digits, periods, underscores or hyphens. Use the same name on `GlassBackdrop`. |
| `dark`, `baseColor` | The screen's dark appearance and the color behind transparent background pixels on Android. Update them with the theme. |
| `color`, `selectedColor`, `fallbackColor` | Normal and selected foreground colors and an opaque fill for fallback drawing. |
| `bodyTint` | Optional overlay. The default is 40% off-white or near-black. Try `'#BA121212'` to darken a panel over bright content. Omit it to restore the default. |
| `radius`, `textSize` | Radius from 0 to 4096, defaulting to half the shorter side. Text size from 1 to 256, default 14. Android uses dp and sp respectively. iOS uses points and Dynamic Type. |
| `label`, `clickable` | A single label is clickable by default. Set `clickable: false` for a caption. Omit both for a passive surface. |
| `items`, `selected` | Supply 2–32 labels and a valid zero-based index. Omit `label` and `clickable`. Only selectors accept `dragReleasePolicy` and `allowVerticalScroll` (default `false`). |
| `enabled`, `active` | Both default to `true`. Set either to `false` to suspend the effect and native input. |
| `priority` | Android allocates resources to a held control first, then by `'high'`, `'normal'` (default) or `'low'` priority. |
| `allowTextures` | Defaults to `false`. Enable on Android only for hardware TextureViews you have permission to sample. |

Each label can be a nonblank string or an object such as `{text: 'Saved', icon: 'ic_star', enabled: true}`. Set `enabled: false` on an individual item to disable it. Use an app drawable with intrinsic dimensions on Android and retain dynamically referenced drawables with `tools:keep` when shrinking. On iOS use an app asset or a system symbol such as `system:star.fill`. Each label can contain up to 1,024 UTF-16 code units and the serialized configuration up to 32,768.

## Events and troubleshooting

`onGlassEvent` receives a `GlassEvent` directly. Read `kind` to distinguish the following cases.

- `press` fires on a native button click. `change` fires once when a different item is selected. `index` is -1 for a surface or button.
- `layout` supplies the minimum `height` in Android dp or iOS points. If equal-width items no longer fit, the control stacks them vertically and reports `UNSUPPORTED`.
- `error` carries a `status` and a diagnostic `message`. `INVALID_CONFIGURATION` leaves the last valid configuration in place. A failed iOS preview restores native selection buttons.
- `status` reports a change in rendering state. `RENDERED` indicates the enhanced effect is active. It does not measure frame time.

For `NOT_READY`, check dimensions and attachment. Android also requires a visible, overlapping source in the same window. Keep the control outside the sampled subtree. A regular WebView, a SurfaceView or a secure window cannot be sampled through this path. If a custom background changes without invalidating its view, increment the backdrop's `revision` once per change. Avoid sending positions or images through JS on every frame.

Android needs API 33 or later and hardware acceleration for live refraction. iOS 26 and later use UIKit Liquid Glass. Earlier systems use native fallback or a system material (`UNSUPPORTED`). Reduce Motion turns off animated refraction. Reduce Transparency uses the fallback fill (`POLICY_RESTRICTED`).

For `DISABLED`, check the screen and control flags. On Android, power or thermal restrictions can temporarily suspend the effect. `BUDGET_EXCEEDED` means the control is waiting for resources. Each additional surface has a rendering cost, even with a shared backdrop. For `FAILED`, preserve the diagnostic information and native controls. Repeatedly remounting a control cannot reset a failed Android session.

## License

Original code is licensed under Apache-2.0. The package includes `LICENSE`, `NOTICE` and `THIRD_PARTY_NOTICES.md`.
