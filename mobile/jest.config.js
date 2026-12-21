module.exports = {
  preset: 'jest-expo',
  setupFiles: ['<rootDir>/jest.setup.js'],
  setupFilesAfterEnv: ['<rootDir>/jest.after-env.js'],
  moduleNameMapper: { '^@/(.*)$': '<rootDir>/src/$1' },
  transformIgnorePatterns: [
    'node_modules/(?!((jest-)?react-native|@react-native(-community)?|expo(nent)?|@expo(nent)?/.*|@expo-google-fonts/.*|react-navigation|@react-navigation/.*|@sentry/react-native|native-base|react-native-svg|@hsp/.*|standard-navigation))',
  ],
  collectCoverageFrom: ['src/**/*.{ts,tsx}'],
  // B-035: the default 5 s is too short on a small computer with coverage on
  testTimeout: 15000,
  testMatch: ['**/*.test.ts?(x)'],
};
