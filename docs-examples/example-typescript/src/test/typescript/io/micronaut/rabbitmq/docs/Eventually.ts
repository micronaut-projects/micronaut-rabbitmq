/** Waits until a condition holds: messages arrive some time after they are sent. */
export async function eventually(condition: () => boolean): Promise<void> {
    const deadline = Date.now() + 10_000;
    while (!condition()) {
        if (Date.now() > deadline) {
            throw new Error("The messages did not arrive in time");
        }
        await new Promise<void>(resolve => setTimeout(resolve, 50));
    }
}
