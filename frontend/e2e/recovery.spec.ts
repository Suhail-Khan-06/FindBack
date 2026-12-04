import { expect, test } from '@playwright/test'
import { register, report } from './helpers'

test('a lost item is matched, verified, handed over and marked returned', async ({ browser }) => {
  const tag = Date.now().toString(36).slice(-5)
  const finder = await register(browser, 'Finn Finder')
  const foundId = await report(finder, {
    type: 'found', category: /Wallets/, title: `Brown leather wallet ${tag}`, color: 'Brown', brand: 'Hidesign',
    description: `Brown bi-fold wallet with a stitched edge, found on a bench. Tag ${tag}.`, location: 'Central Library',
    question: 'What is tucked behind the card slots?', answer: 'A folded bus pass and a photo of a dog.',
  })

  const owner = await register(browser, 'Olivia Owner')
  const lostId = await report(owner, {
    type: 'lost', category: /Wallets/, title: `Brown leather wallet ${tag}`, color: 'Brown', brand: 'Hidesign',
    description: `Lost my brown bi-fold Hidesign wallet with stitched edges near the library. Tag ${tag}.`,
    location: 'Central Library',
  })

  // The matching engine suggests the found wallet, with an explanation.
  await expect(owner.getByText('Suggested matches')).toBeVisible()
  const card = owner.getByRole('listitem').filter({ hasText: `Brown leather wallet ${tag}` })
  await expect(card.getByText('Same brand (Hidesign)')).toBeVisible()
  await card.getByRole('link', { name: 'This is mine' }).click()

  // The claimant sees the finder's private question, never the expected answer.
  await expect(owner.getByText('What is tucked behind the card slots?')).toBeVisible()
  await expect(owner.getByText(/photo of a dog/)).toHaveCount(0)
  await owner.getByLabel('Your answer').fill('A bus pass and a picture of my dog')
  await owner.getByRole('button', { name: 'Send claim' }).click()
  await expect(owner).toHaveURL(/\/claims\/\d+$/)
  const claimUrl = owner.url()
  await expect(owner.getByText('Awaiting review').first()).toBeVisible()

  // The finder is notified and must explicitly approve.
  await finder.goto('/inbox')
  await expect(finder.getByText(/New ownership claim/).first()).toBeVisible()
  await finder.goto(claimUrl)
  await finder.getByRole('button', { name: /Approve claim/ }).click()
  await finder.getByRole('button', { name: 'Approve', exact: true }).click()
  await expect(finder.getByText('Approved').first()).toBeVisible()

  // They coordinate privately.
  await finder.getByRole('textbox', { name: 'Message' }).fill('Meet at the library desk at 4?')
  await finder.getByRole('button', { name: 'Send message' }).click()
  await owner.reload()
  await expect(owner.getByText('Meet at the library desk at 4?')).toBeVisible()

  // Returned only after both confirm.
  await finder.getByRole('button', { name: /Confirm handover/ }).click()
  await finder.getByRole('button', { name: 'Yes, confirm' }).click()
  await expect(finder.getByText(/Waiting for the other person/)).toBeVisible()
  await finder.goto(`/items/${foundId}`)
  await expect(finder.getByText('Handover pending')).toBeVisible()

  await owner.reload()
  await owner.getByRole('button', { name: /Confirm handover/ }).click()
  await owner.getByRole('button', { name: 'Yes, confirm' }).click()
  await expect(owner.getByText(/Both sides confirmed the handover/)).toBeVisible()

  await owner.goto(`/items/${lostId}`)
  await expect(owner.getByText('Returned').first()).toBeVisible()
  await owner.goto('/history')
  await expect(owner.getByText(`Brown leather wallet ${tag}`)).toBeVisible()
  await expect(owner.getByText('You got it back')).toBeVisible()
})

test('a wrong answer is declined and the item stays available', async ({ browser }) => {
  const tag = Date.now().toString(36).slice(-5)
  const finder = await register(browser, 'Gita Finder')
  const foundId = await report(finder, {
    type: 'found', category: /Keys/, title: `Bike key ${tag}`, description: `Single bike key with a green tag ${tag}.`,
    location: 'Main Gate & Security Desk', question: 'What is written on the tag?', answer: 'The number 47',
  })
  const impostor = await register(browser, 'Ian Impostor')
  await impostor.goto(`/items/${foundId}/claim`)
  await impostor.getByLabel('Your answer').fill('Nothing is written on it')
  await impostor.getByRole('button', { name: 'Send claim' }).click()
  await expect(impostor).toHaveURL(/\/claims\/\d+$/)
  const claimUrl = impostor.url()

  await finder.goto(claimUrl)
  await finder.getByRole('button', { name: 'Decline' }).click()
  await finder.getByLabel(/Reason/).fill('The answer does not match.')
  await finder.getByRole('button', { name: 'Decline claim' }).click()
  await expect(finder.getByText('Not approved').first()).toBeVisible()

  await impostor.reload()
  await expect(impostor.getByText('Not approved').first()).toBeVisible()
  await expect(impostor.getByText('The answer does not match.')).toBeVisible()
  await finder.goto(`/items/${foundId}`)
  await expect(finder.getByRole('link', { name: 'See suggested matches' })).toBeVisible()
})
