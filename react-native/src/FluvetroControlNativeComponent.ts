import {codegenNativeComponent, type CodegenTypes, type ViewProps} from 'react-native';

export type Payload = Readonly<{
  kind: string;
  index: CodegenTypes.Int32;
  status: string;
  message: string;
  height: CodegenTypes.Int32;
}>;

interface NativeProps extends ViewProps {
  configuration?: string;
  onGlassEvent?: CodegenTypes.DirectEventHandler<Payload>;
}

export default codegenNativeComponent<NativeProps>('FluvetroControl');
