import type { Meta, StoryObj } from '@storybook/react-vite';
import { Button } from './Button';
import '../styles.css';
const meta = {
  title: 'Starter/Button',
  component: Button,
  args: { children: 'Start learning' },
} satisfies Meta<typeof Button>;
export default meta;
type Story = StoryObj<typeof meta>;
export const Primary: Story = {};
export const Disabled: Story = { args: { disabled: true } };
