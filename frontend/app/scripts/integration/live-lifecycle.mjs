// Own partial allocation until transfer, and attempt each cleanup independently.
function errorClass(error) {
  return error instanceof Error ? error.name : 'UnknownError';
}

async function closeResource(resource) {
  if (!resource) return { status: 'not_created' };
  try {
    await resource.close();
    return { status: 'closed' };
  } catch (error) {
    return { status: 'failed', errorClass: errorClass(error) };
  }
}

async function closeResources({ context, browser }) {
  const contextResult = await closeResource(context);
  const browserResult = await closeResource(browser);
  return {
    context: contextResult,
    browser: browserResult,
    passed: contextResult.status !== 'failed' && browserResult.status !== 'failed',
  };
}

class BrowserInitializationFailure extends Error {
  constructor(causeClass, cleanup) {
    super('Scoped browser initialization failed.');
    this.name = 'BrowserInitializationFailure';
    this.details = { causeClass, cleanup };
  }
}

export async function openSession(browserType) {
  let browser;
  let context;
  try {
    browser = await browserType.launch({ headless: true });
    context = await browser.newContext({ ignoreHTTPSErrors: false });
    const page = await context.newPage();
    return { browser, context, page };
  } catch (error) {
    const cleanup = await closeResources({ context, browser });
    throw new BrowserInitializationFailure(errorClass(error), cleanup);
  }
}

export async function finishSession(resources, result, publish) {
  result.cleanup = await closeResources(resources);
  if (!result.cleanup.passed) {
    result.status = 'failed';
    result.stage = 'browser_cleanup';
  }
  await publish(result);
  return result.cleanup.passed;
}
