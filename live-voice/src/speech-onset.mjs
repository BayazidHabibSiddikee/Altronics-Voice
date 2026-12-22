// The SDK's default barge-in only notifies while its server pipeline is active.
// Android may still be draining a large PCM frame after the pipeline ended.
export function withPlaybackCutoff(provider, notify) {
  return {
    createSession(hooks) {
      return provider.createSession({
        ...hooks,
        onSpeechStart(...args) {
          notify();
          hooks.onSpeechStart?.(...args);
        }
      });
    }
  };
}
