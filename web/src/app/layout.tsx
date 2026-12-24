import type { Metadata } from 'next';
import { Noto_Sans, Noto_Sans_Devanagari } from 'next/font/google';
import { connection } from 'next/server';
import type { ReactNode } from 'react';
import { Providers } from './providers';
import './globals.css';

const notoSans = Noto_Sans({ subsets: ['latin'], variable: '--font-noto-sans' });
const notoDevanagari = Noto_Sans_Devanagari({ subsets: ['devanagari'], variable: '--font-noto-devanagari' });

export const metadata: Metadata = {
  title: 'HSP',
  // a phone browser must not turn typed text into links (F-008 AC-9.2)
  formatDetection: { telephone: false, email: false, address: false },
};

export default async function RootLayout({ children }: { children: ReactNode }) {
  // Every page is made per request. Without this the pages would be static, get no nonce, and the content security
  // policy would block their scripts (design 6.2). It also keeps the pages out of shared caches.
  await connection();
  return (
    <html lang="en" className={`${notoSans.variable} ${notoDevanagari.variable}`}>
      <body>
        <Providers>{children}</Providers>
      </body>
    </html>
  );
}
