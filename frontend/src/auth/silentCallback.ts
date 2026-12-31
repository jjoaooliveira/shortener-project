import { userManager } from './userManager'

// Runs inside the hidden iframe: it only hands the provider's answer to the page that opened it.
void userManager.signinSilentCallback()
