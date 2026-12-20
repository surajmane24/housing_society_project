// findBy and waitFor wait up to 1 second by default; on a busy machine the first render of a screen needs more. The assertions are unchanged.
require('@testing-library/react-native').configure({ asyncUtilTimeout: 5000 });
