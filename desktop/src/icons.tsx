import {
  BookOpen,
  Briefcase,
  Camera,
  Gamepad2,
  Globe,
  Heart,
  MessagesSquare,
  Music,
  Newspaper,
  ShieldBan,
  ShoppingCart,
  Trophy,
  Tv,
  Users,
  Video,
  Wallet,
  type LucideIcon,
} from "lucide-react";

/** Icons a block group can use. Keys are stored in the config. */
export const GROUP_ICONS: Record<string, { icon: LucideIcon; label: string }> = {
  users: { icon: Users, label: "Mạng xã hội" },
  messages: { icon: MessagesSquare, label: "Tin nhắn" },
  video: { icon: Video, label: "Video" },
  tv: { icon: Tv, label: "Phim" },
  newspaper: { icon: Newspaper, label: "Tin tức" },
  cart: { icon: ShoppingCart, label: "Mua sắm" },
  gamepad: { icon: Gamepad2, label: "Game" },
  music: { icon: Music, label: "Âm nhạc" },
  camera: { icon: Camera, label: "Ảnh" },
  wallet: { icon: Wallet, label: "Tài chính" },
  trophy: { icon: Trophy, label: "Thể thao" },
  heart: { icon: Heart, label: "Hẹn hò" },
  book: { icon: BookOpen, label: "Đọc" },
  briefcase: { icon: Briefcase, label: "Công việc" },
  globe: { icon: Globe, label: "Web" },
  shield: { icon: ShieldBan, label: "Khác" },
};

export function GroupIcon({ name, size = 16 }: { name: string; size?: number }) {
  const Icon = (GROUP_ICONS[name] ?? GROUP_ICONS.shield).icon;
  return <Icon size={size} strokeWidth={1.75} />;
}
