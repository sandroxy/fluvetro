import {codegenNativeComponent, type CodegenTypes, type ViewProps} from 'react-native';

interface NativeProps extends ViewProps {
  sourceName?: string;
  revision?: CodegenTypes.Int32;
}

export default codegenNativeComponent<NativeProps>('FluvetroSource', {excludedPlatforms: ['iOS']});
